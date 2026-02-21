package com.jqlh.lee.app.domain.executor

import android.util.Log
import com.jqlh.lee.app.domain.guard.ExecutionGuard
import com.jqlh.lee.app.domain.license.LicenseManager
import com.jqlh.lee.app.domain.model.StrategySignal
import java.util.UUID

/**
 * 带有全量安全锁的交易执行器装饰器。
 * 顺序：License -> API Verification Gate (SSOT) -> Risk Gate -> Safety Gate -> Human Confirmation Gate -> Session
 * 指令 5.3：升级为 Gate Awareness (Role + 血缘感知)。
 */
class GuardedTradeExecutor(
    private val delegateProvider: () -> TradeExecutor,
    private val guard: ExecutionGuard,
    private val licenseManager: LicenseManager,
    private val safetyGate: FinalTradeSafetyGate,
    private val humanConfirmationGate: HumanConfirmationGate,
    private val apiVerificationRepository: ApiVerificationStateRepository,
    private val confirmationStore: HumanConfirmationStore,
    private val historyRepository: ExecutionHistoryRepository,
    private val journalRepository: ExecutionJournalRepository,
    private val timeProvider: com.jqlh.lee.app.domain.util.TimeProvider = com.jqlh.lee.app.domain.util.SystemTimeProvider()
) : TradeExecutor {

    private val TAG = "GuardedTradeExecutor"

    private val delegate by lazy { delegateProvider() }

    /**
     * 指令 6.1: 结构化 Gate Snapshot 日志。
     * 指令 6.1-b.5: 严格记录快照来源。
     * 指令 6.1-c: 语义澄清与日志规范化。
     */
    private fun emitGateSnapshot(
        attempt: ExecutionAttempt,
        decision: GuardedDecision,
        result: ExecutionResult
    ) {
        val role = attempt.role
        val snapshot = attempt.gateSnapshot

        val license = if (decision.licenseResult == GateResult.ALLOW) "ALLOW" else "DENY"

        val risk = if (role == AttemptRole.REPLAY || role == AttemptRole.CONFIRM_CONTINUE) {
            "FROM_SNAPSHOT"
        } else {
            if (decision.riskResult == GateResult.ALLOW) "PASS" else "BLOCK"
        }

        val human = when {
            role == AttemptRole.REPLAY -> "SKIPPED"
            result is ExecutionResult.NeedHumanConfirmation -> "REQUIRED"
            role == AttemptRole.CONFIRM_CONTINUE && (result is ExecutionResult.Allowed || result is ExecutionResult.Failed) -> "CONSUMED"
            else -> "SKIPPED"
        }

        // 指令 6.1-c: 明确分离 Gate 层与 Execution 层
        val gateDecision = when (decision.finalResult) {
            is DecisionResult.Allowed, is DecisionResult.NeedConfirmation -> "ALLOW"
            else -> "DENY"
        }

        val executionResult = when (result) {
            is ExecutionResult.Allowed -> "EXECUTED"
            is ExecutionResult.NeedHumanConfirmation -> "WAITING_CONFIRMATION"
            is ExecutionResult.Denied -> {
                if (decision.finalResult is DecisionResult.Blocked) {
                    when (decision.finalResult.reason) {
                        BlockedReason.API_NOT_VERIFIED, BlockedReason.LICENSE_EXPIRED -> "DENIED_HARD_GATE"
                        BlockedReason.RISK_DENIED -> "DENIED_RISK"
                        BlockedReason.SAFETY_DENIED -> "DENIED_SAFETY"
                        else -> "DENIED_HARD_GATE"
                    }
                } else "DENIED_HARD_GATE"
            }
            is ExecutionResult.Failed -> "FAILED_EXECUTION"
        }

        val executor = if (executionResult == "EXECUTED") "ENABLED" else "DISABLED"
        val source = if (snapshot.id != null) "SNAPSHOT(${snapshot.id.toString().take(6)})" else "REALTIME"

        val logTag = if (role == AttemptRole.USER) "[GATE SNAPSHOT CREATED]" else "[GATE SNAPSHOT APPLIED]"

        val logMsg = "$logTag " +
                "attemptId=${attempt.id} " +
                "mode=${attempt.executionMode} " +
                "role=$role " +
                "license=$license " +
                "risk=$risk " +
                "human=$human " +
                "executor=$executor " +
                "gateDecision=$gateDecision " +
                "executionResult=$executionResult " +
                "deterministic=${snapshot.deterministic} " +
                "snapshotStatus=${snapshot.status} " +
                "source=${snapshot.source}"

        Log.i(TAG, logMsg)
    }

    private fun replayPreflightCheck(attempt: ExecutionAttempt): DecisionResult? {
        if (attempt.role != AttemptRole.REPLAY) return null

        val originalId = attempt.originalAttemptId ?: return DecisionResult.Blocked(
            BlockedReason.REPLAY_ORIGINAL_ATTEMPT_NOT_FOUND,
            "REPLAY_ORIGINAL_NOT_ALLOWED"
        )

        // 1. Snapshot check
        if (attempt.gateSnapshot.licenseResult == GateResult.PENDING ||
            attempt.gateSnapshot.riskResult == GateResult.PENDING) {
            return DecisionResult.Blocked(
                BlockedReason.REPLAY_SNAPSHOT_MISSING,
                "REPLAY_SNAPSHOT_MISSING"
            )
        }

        // 2. Original status check
        val originalRecord = historyRepository.getRecordByAttemptId(originalId)
        if (originalRecord == null || originalRecord.status != ExecutionStatus.EXECUTED) {
            return DecisionResult.Blocked(
                BlockedReason.REPLAY_ORIGINAL_GATE_NOT_PASSED,
                "REPLAY_ORIGINAL_NOT_ALLOWED"
            )
        }

        // 3. Determinism check
        if (!attempt.strategyDefinition.isDeterministic) {
            return DecisionResult.Blocked(
                BlockedReason.REPLAY_NOT_DETERMINISTIC,
                "REPLAY_NOT_DETERMINISTIC"
            )
        }

        return null
    }

    override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        val updatedAttempt = attempt.copy(role = role)
        val entranceError = verifyEntranceInvariants(updatedAttempt)
        if (entranceError != null) {
            if (entranceError is ExecutionResult.Denied) {
                // 指令 7.2: 补全用户级拒绝原因
                return entranceError.copy(reason = UserFacingReasonMapper.fromBlockedReason(null, entranceError.technicalReason))
            }
            return entranceError
        }

        return performGuardedAction(updatedAttempt) {
            delegate.execute(updatedAttempt, role)
        }
    }

    override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        val updatedAttempt = attempt.copy(role = role)
        val entranceError = verifyEntranceInvariants(updatedAttempt)
        if (entranceError != null) {
             if (entranceError is ExecutionResult.Denied) {
                // 指令 7.2: 补全用户级拒绝原因
                return entranceError.copy(reason = UserFacingReasonMapper.fromBlockedReason(null, entranceError.technicalReason))
            }
            return entranceError
        }

        return performGuardedAction(updatedAttempt) {
            delegate.executeAndVerify(updatedAttempt, role)
        }
    }

    private fun verifyEntranceInvariants(attempt: ExecutionAttempt): ExecutionResult? {
        val role = attempt.role
        val snapshot = attempt.gateSnapshot

        // 校验点 1: Audit Role MUST use Deterministic Provider
        if (role == AttemptRole.REPLAY || role == AttemptRole.BACKTEST) {
            if (timeProvider.sourceType == SnapshotSource.REALTIME) {
                val msg = "DENIED_HARD: Non-deterministic time source in ${role.name}"
                if (com.jqlh.lee.app.BuildConfig.DEBUG) {
                    error("[FATAL] Replay attempted with Realtime TimeProvider")
                } else {
                    Log.e(TAG, msg)
                    return ExecutionResult.Denied(msg)
                }
            }
        }

        // 校验点 2 & 3: Snapshot 强校验 (针对 REPLAY / CONFIRM_CONTINUE / BACKTEST)
        if (role == AttemptRole.REPLAY || role == AttemptRole.CONFIRM_CONTINUE || role == AttemptRole.BACKTEST) {
             // 校验点 2: Snapshot 来源一致性 (Backtest 允许 allPass 衍生，但在此处已由 ViewModel 冻结)
             if (!snapshot.frozen || snapshot.source != SnapshotSource.SNAPSHOT || snapshot.status != SnapshotStatus.FROZEN) {
                 val msg = "Role $role requires frozen snapshot with SNAPSHOT source"
                 if (com.jqlh.lee.app.BuildConfig.DEBUG) {
                     error(msg)
                 } else {
                     Log.e(TAG, "AuditViolation: $msg")
                     return ExecutionResult.Denied("DENIED_HARD: Invalid snapshot state for $role")
                 }
             }

             // 校验点 3: TimeProvider 与 Snapshot 的强绑定
             if (timeProvider.sourceType != snapshot.timeSourceType) {
                 val msg = "TimeProvider sourceType (${timeProvider.sourceType}) mismatch with snapshot (${snapshot.timeSourceType}) at $role entry"
                 if (com.jqlh.lee.app.BuildConfig.DEBUG) {
                     error(msg)
                 } else {
                     Log.e(TAG, "AuditViolation: $msg")
                     return ExecutionResult.Denied("DENIED_HARD: Time source mismatch")
                 }
             }
        }
        return null
    }

    /**
     * 判断是否可以发起人工确认。
     */
    fun canRequestHumanConfirmation(attempt: ExecutionAttempt): Boolean {
        if (!attempt.role.requiresHumanConfirmation()) return false

        val signals = collectGateSignals(attempt)
        val decision = GuardedDecisionEngine.decide(attempt, signals, timeProvider)

        return decision.finalResult is DecisionResult.NeedConfirmation || decision.finalResult is DecisionResult.Allowed
    }

    /**
     * 指令 6.1: 阶段一 - 收集外部闸口信号。
     */
    private fun collectGateSignals(attempt: ExecutionAttempt): GateSignals {
        val gateContext = TradeContext(
            isExecutable = (attempt.signal.side != StrategySignal.HOLD),
            timestamp = timeProvider.now()
        )
        val safety = safetyGate.check(gateContext)
        val token = confirmationStore.current()

        // 指令 6.1-b.2: 仅在非冻结快照时评估风险
        // 指令 7.1: BACKTEST 在首次执行（非冻结）时也需要评估风险
        val risk = if ((attempt.role == AttemptRole.USER || attempt.role == AttemptRole.BACKTEST) &&
            !attempt.gateSnapshot.frozen && attempt.gateSnapshot.id == null) {
            RiskGateEvaluator.evaluate(
                signal = attempt.signal,
                snapshot = attempt.riskSnapshot,
                gateSnapshot = attempt.gateSnapshot
            )
        } else {
            null
        }

        return GateSignals(safety, token, risk)
    }

    private fun performGuardedAction(
        attempt: ExecutionAttempt,
        action: () -> ExecutionResult
    ): ExecutionResult {
        val attemptId = attempt.id
        val role = attempt.role
        val originalId = attempt.originalAttemptId
        val parentId = attempt.parentAttemptId

        // 指令 5.3.5 & 5.4.5：符合验收标准的详细执行日志
        val roleTag = when (role) {
            AttemptRole.USER -> "[USER EXECUTION]"
            AttemptRole.CONFIRM_CONTINUE -> "[CONFIRM_CONTINUE EXECUTION]"
            AttemptRole.BACKTEST -> "[BACKTEST EXECUTION]"
            AttemptRole.REPLAY -> "[REPLAY EXECUTION]\n" +
                                 "deterministic=${attempt.strategyDefinition.isDeterministic}\n" +
                                 "gateSource=SNAPSHOT\n" +
                                 "confirmation=SKIPPED"
        }
        Log.i(TAG, "$roleTag attemptId=$attemptId, role=$role, mode=${attempt.executionMode}, originalAttemptId=$originalId, parentAttemptId=$parentId")

        // 🎯 Idempotency Guard (Phase 8.4)
        val existingRecord = historyRepository.getRecordByAttemptId(attemptId)
        if (existingRecord != null && existingRecord.status != ExecutionStatus.INIT) {
            Log.w(TAG, "[IDEMPOTENCY] Attempt $attemptId already processed with status ${existingRecord.status}. Rejecting.")
            return ExecutionResult.Denied("Duplicate attempt: $attemptId", UserFacingReason.Unknown)
        }

        Log.i(TAG, "[EXECUTION RECORD CREATED] attemptId=$attemptId, result=INIT, mode=${attempt.executionMode}")

        // 指令 5.4.1: Replay Preflight
        val preflight = replayPreflightCheck(attempt)
        if (preflight != null && preflight is DecisionResult.Blocked) {
             val userFacing = UserFacingReasonMapper.fromBlockedReason(preflight.reason, preflight.message)
             val decision = GuardedDecision(
                 finalResult = preflight,
                 licenseResult = attempt.gateSnapshot.licenseResult,
                 riskResult = attempt.gateSnapshot.riskResult,
                 confirmationResult = attempt.gateSnapshot.confirmationResult,
                 reason = userFacing
             )
             val result = ExecutionResult.Denied(preflight.message, userFacing)

             emitGateSnapshot(attempt, decision, result)

             finalizeJournal(attempt, "BLOCKED", preflight.reason, decision, preflight.message)
             recordStatus(attempt, ExecutionStatus.DENIED_HARD_GATE, preflight.message, decision, preflight.reason)
             return result
        }

        // 初始记录，结果均为 PENDING
        recordStatus(attempt, ExecutionStatus.INIT, null, null)

        // 指令 6.1-b.2/3: 统一决策流，消除特判
        val signals = if (role == AttemptRole.REPLAY) GateSignals() else collectGateSignals(attempt)


        val decision = GuardedDecisionEngine.decide(attempt, signals, timeProvider)
        return processDecision(attempt, signals, decision, action)
    }

    /**
     * 统一决策处理逻辑。
     * 指令 7.1: REAL PAPER BACKTEST REPLAY 共用此逻辑。
     */
    private fun processDecision(
        attempt: ExecutionAttempt,
        signals: GateSignals,
        decision: GuardedDecision,
        action: () -> ExecutionResult
    ): ExecutionResult {
        val role = attempt.role

        return when (val finalRes = decision.finalResult) {
            is DecisionResult.Blocked -> {
                Log.w(TAG, "[EXECUTION BLOCKED] Role: $role, Reason: ${finalRes.reason}, Message: ${finalRes.message}")
                val userFacing = decision.reason
                val result = ExecutionResult.Denied(finalRes.message, userFacing)

                emitGateSnapshot(attempt, decision, result)
                finalizeJournal(attempt, "BLOCKED", finalRes.reason, decision, finalRes.message)
                recordStatus(attempt, ExecutionStatus.DENIED_HARD_GATE, finalRes.message, decision, finalRes.reason)
                result
            }
            is DecisionResult.NeedConfirmation -> {
                // 仅 USER + REAL 模式需要人工确认
                if (attempt.executionMode == TradeExecutionMode.REAL && role == AttemptRole.USER) {
                    val tokenId = confirmationStore.put(
                        signalHash = attempt.signal.hash(),
                        attemptId = attempt.id,
                        strategyId = attempt.strategyDefinition.strategyId,
                        strategyVersion = attempt.strategyDefinition.version,
                        strategyFingerprint = attempt.strategyDefinition.fingerprint,
                        ttlMillis = 30000,
                        timeProvider = timeProvider
                    )
                    Log.i(TAG, "[CONFIRMATION REQUIRED] attemptId=${attempt.id}")
                    val result = ExecutionResult.NeedHumanConfirmation(attempt.signal, attempt.id)
                    emitGateSnapshot(attempt, decision, result)
                    finalizeJournal(attempt, "WAITING_CONFIRMATION", null, decision, "Waiting for user confirmation")
                    recordStatus(attempt, ExecutionStatus.CONFIRMATION_REQUIRED, "Waiting for user confirmation", decision)
                    result
                } else {
                    // 其他模式（PAPER/BACKTEST）自动通过
                    handleAllowedExecution(attempt, null, decision, action)
                }
            }
            is DecisionResult.Allowed -> {
                // 如果是 CONFIRM_CONTINUE，需要验证并消费令牌
                if (role == AttemptRole.CONFIRM_CONTINUE) {
                    val token = signals.confirmationToken
                    if (token == null) {
                        return abortExecution(attempt, decision, "Human confirmation token missing", BlockedReason.CONFIRMATION_MISSING)
                    }
                    val rootAttemptId = attempt.originalAttemptId ?: attempt.id
                    if (!confirmationStore.consume(token.id, rootAttemptId)) {
                        return abortExecution(attempt, decision, "Token invalid or already used", BlockedReason.CONFIRMATION_ALREADY_USED, token.id)
                    }
                    handleAllowedExecution(attempt, token, decision, action)
                } else {
                    handleAllowedExecution(attempt, null, decision, action)
                }
            }
            else -> {
                val result = ExecutionResult.Denied("Internal error")
                emitGateSnapshot(attempt, decision, result)
                result
            }
        }
    }

    private fun abortExecution(
        attempt: ExecutionAttempt,
        decision: GuardedDecision,
        reason: String,
        blockedReason: BlockedReason,
        tokenId: UUID? = null
    ): ExecutionResult {
        Log.e(TAG, "[SECURITY] $reason — execution aborted")
        val userFacing = UserFacingReasonMapper.fromBlockedReason(blockedReason, reason)
        val result = ExecutionResult.Denied(reason, userFacing)
        emitGateSnapshot(attempt, decision, result)
        finalizeJournal(attempt, "FAILED", blockedReason, decision, reason, tokenId)
        recordStatus(attempt, ExecutionStatus.FAILED, reason, decision, blockedReason)
        return result
    }

    private fun handleAllowedExecution(
        attempt: ExecutionAttempt,
        token: HumanConfirmationToken?,
        decision: GuardedDecision,
        action: () -> ExecutionResult
    ): ExecutionResult {
        val tokenId = token?.id

        if (attempt.executionMode == TradeExecutionMode.PAPER) {
            Log.i(TAG, "[PAPER MODE] Skipping network call.")
            val result = ExecutionResult.Allowed("MOCK_SUCCESS")

            emitGateSnapshot(attempt, decision, result)

            finalizeJournal(attempt, "ALLOWED", BlockedReason.NONE, decision, "MOCK_SUCCESS", tokenId)
            recordStatus(attempt, ExecutionStatus.EXECUTED, "MOCK_SUCCESS", decision)
            return result
        }

        val session = OneTimeExecutionSession()
        var outcome: ExecutionResult = ExecutionResult.Denied("Session failed to start")

        try {
            session.run {
                outcome = action()
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Execution failed"
            outcome = if (attempt.role == AttemptRole.REPLAY) {
                ExecutionResult.Denied(msg)
            } else {
                ExecutionResult.Failed(msg)
            }
        }

        val finalOutcome = outcome
        emitGateSnapshot(attempt, decision, finalOutcome)

        when (finalOutcome) {
            is ExecutionResult.Allowed -> {
                finalizeJournal(attempt, "ALLOWED", BlockedReason.NONE, decision, finalOutcome.locks, tokenId)
                recordStatus(attempt, ExecutionStatus.EXECUTED, finalOutcome.locks, decision)
            }
            is ExecutionResult.Denied -> {
                val blockedReason = if (attempt.role == AttemptRole.REPLAY) BlockedReason.REPLAY_DENIED_HARD_GATE else null
                finalizeJournal(attempt, "BLOCKED", blockedReason, decision, finalOutcome.technicalReason, tokenId)
                recordStatus(attempt, ExecutionStatus.DENIED_HARD_GATE, finalOutcome.technicalReason, decision, blockedReason)
            }
            is ExecutionResult.Failed -> {
                finalizeJournal(attempt, "FAILED", null, decision, finalOutcome.message, tokenId)
                recordStatus(attempt, ExecutionStatus.FAILED, finalOutcome.message, decision)
            }
            else -> {}
        }

        if (finalOutcome is ExecutionResult.Allowed) {
            Log.i(TAG, "[EXECUTION RESULT] attemptId=${attempt.id}, status=EXECUTED")
        }
        return finalOutcome
    }

    private fun recordStatus(
        attempt: ExecutionAttempt,
        status: ExecutionStatus,
        reason: String? = null,
        decision: GuardedDecision? = null,
        blockedReason: BlockedReason? = null,
        executionPrice: Double? = null
    ) {
        val originalId = attempt.originalAttemptId
        val snapshot = attempt.gateSnapshot

        // 指令 6.1-b.4: deterministic 字段单一来源
        var isDeterministic: Boolean? = if (attempt.role == AttemptRole.USER) null else snapshot.deterministic

        if (originalId != null && attempt.role == AttemptRole.USER) {
             val originalRecord = historyRepository.getRecordByAttemptId(originalId)
             if (originalRecord != null) {
                 isDeterministic = (originalRecord.status == status)
             }
        }

        if (originalId != null && (status != ExecutionStatus.INIT || attempt.role != AttemptRole.REPLAY)) {
            val resultTag = if (attempt.role == AttemptRole.REPLAY) "[REPLAY RESULT]" else "[EXECUTION RESULT]"
            Log.i(TAG, "$resultTag attemptId=${attempt.id}, originalAttemptId=$originalId, executionResult=$status, deterministic=$isDeterministic, snapshotFullyApplied=${snapshot.frozen}")
        }

        // 指令 6.3-A1 & A2: 统一 Gate Decision 与 Execution Result 的语义映射
        val finalGateDecision: GateResult
        val outcome: ExecutionOutcome

        when {
            status == ExecutionStatus.EXECUTED -> {
                finalGateDecision = GateResult.ALLOW
                outcome = ExecutionOutcome.ALLOWED
            }
            status == ExecutionStatus.CONFIRMATION_REQUIRED -> {
                finalGateDecision = GateResult.ALLOW
                outcome = ExecutionOutcome.WAITING_CONFIRMATION
            }
            status == ExecutionStatus.DENIED_HARD_GATE -> {
                finalGateDecision = GateResult.DENY
                // 指令 6.3-A1: 区分 SOFT DENY (RISK)
                outcome = if (decision?.finalResult is DecisionResult.Blocked && decision.finalResult.reason == BlockedReason.RISK_DENIED) {
                    ExecutionOutcome.BLOCKED_SOFT
                } else {
                    ExecutionOutcome.BLOCKED
                }
            }
            status == ExecutionStatus.FAILED -> {
                finalGateDecision = if (decision?.finalResult is DecisionResult.Blocked) GateResult.DENY else GateResult.ALLOW
                outcome = if (finalGateDecision == GateResult.DENY) ExecutionOutcome.BLOCKED else ExecutionOutcome.FAILED_EXECUTION
            }
            else -> {
                finalGateDecision = GateResult.PENDING
                outcome = ExecutionOutcome.FAILED_EXECUTION // Should not happen for terminal states
            }
        }

        val attemptType = when (attempt.role) {
            AttemptRole.USER -> AttemptType.USER
            AttemptRole.CONFIRM_CONTINUE -> AttemptType.CONFIRM_CONTINUE
            AttemptRole.REPLAY -> AttemptType.REPLAY
            AttemptRole.BACKTEST -> AttemptType.BACKTEST
        }

        val humanStatus = when {
            attempt.role == AttemptRole.REPLAY -> HumanConfirmationStatus.SKIPPED
            status == ExecutionStatus.CONFIRMATION_REQUIRED -> HumanConfirmationStatus.REQUIRED
            attempt.role == AttemptRole.CONFIRM_CONTINUE -> HumanConfirmationStatus.CONSUMED
            else -> HumanConfirmationStatus.SKIPPED
        }

        val userFacingReason = if (status == ExecutionStatus.DENIED_HARD_GATE || status == ExecutionStatus.FAILED) {
            val effectiveBlockedReason = blockedReason ?: (decision?.finalResult as? DecisionResult.Blocked)?.reason
            UserFacingReasonMapper.fromBlockedReason(effectiveBlockedReason, reason)
        } else if (status == ExecutionStatus.EXECUTED) {
            UserFacingReason.Success
        } else if (status == ExecutionStatus.CONFIRMATION_REQUIRED) {
            UserFacingReason.WaitingConfirmation
        } else {
            UserFacingReason.Unknown
        }

        val record = ExecutionRecord(
            attemptId = attempt.id,
            id = attempt.id.toString(),
            symbol = attempt.signal.symbol,
            createdAt = attempt.signalSnapshot.createdAt,
            time = attempt.signalSnapshot.createdAt,
            signalHash = attempt.signalSnapshot.signalHash,
            signalType = attempt.signal.side.name,
            signalVersion = attempt.signalSnapshot.schemaVersion,
            gateSummary = attempt.gateSnapshot.summary() + ", RiskId=${attempt.riskSnapshot.id.toString().take(6)}",
            executionMode = attempt.executionMode,
            role = attempt.role,
            status = status,
            failureReason = reason,
            originalAttemptId = originalId,
            parentAttemptId = attempt.parentAttemptId,
            isDeterministic = isDeterministic,
            licenseResult = decision?.licenseResult ?: attempt.gateSnapshot.licenseResult,
            riskResult = decision?.riskResult ?: attempt.gateSnapshot.riskResult,
            confirmationResult = decision?.confirmationResult ?: attempt.gateSnapshot.confirmationResult,
            gateDecision = finalGateDecision,
            gateSource = snapshot.source,
            snapshotId = snapshot.id,
            snapshotStatus = snapshot.status,
            attemptType = attemptType,
            replayIntegrity = if (attempt.role == AttemptRole.REPLAY) ReplayIntegrity(
                deterministic = isDeterministic ?: false,
                snapshotFullyApplied = snapshot.frozen,
                dataIntegrity = if (snapshot.signalSource != null) snapshot.signalSource.dataHash.isNotEmpty() else true
            ) else null,
            humanConfirmationStatus = humanStatus,
            signalSourceHash = snapshot.signalSource?.dataHash,
            reason = userFacingReason,
            executionPrice = executionPrice,
            price = executionPrice ?: 0.0,
            quantity = attempt.signal.size.toDoubleOrNull() ?: 0.0
        )
        historyRepository.addRecord(record)
    }

    private fun finalizeJournal(
        attempt: ExecutionAttempt,
        result: String, // String from Executor, mapped below
        blockedReason: BlockedReason?,
        decision: GuardedDecision,
        failureReason: String? = null,
        tokenId: UUID? = null
    ) {
        val snapshot = attempt.gateSnapshot
        val strategy = attempt.strategyDefinition
        val risk = attempt.riskSnapshot

        // 指令 6.3-A1: 严格 Journal 语义映射
        val gateDecision: GateResult
        val outcome: ExecutionOutcome

        when (result) {
            "ALLOWED" -> {
                gateDecision = GateResult.ALLOW
                outcome = ExecutionOutcome.ALLOWED
            }
            "BLOCKED" -> {
                gateDecision = GateResult.DENY
                // 指令 6.3-A1: 区分 SOFT DENY (RISK)
                outcome = if (decision.finalResult is DecisionResult.Blocked && decision.finalResult.reason == BlockedReason.RISK_DENIED) {
                    ExecutionOutcome.BLOCKED_SOFT
                } else {
                    ExecutionOutcome.BLOCKED
                }
            }
            "FAILED" -> {
                gateDecision = if (decision.finalResult is DecisionResult.Blocked) GateResult.DENY else GateResult.ALLOW
                outcome = if (gateDecision == GateResult.DENY) ExecutionOutcome.BLOCKED else ExecutionOutcome.FAILED_EXECUTION
            }
            else -> {
                // Handle WAITING_CONFIRMATION if passed as result
                gateDecision = GateResult.ALLOW
                outcome = ExecutionOutcome.WAITING_CONFIRMATION
            }
        }

        val attemptType = when (attempt.role) {
            AttemptRole.USER -> AttemptType.USER
            AttemptRole.CONFIRM_CONTINUE -> AttemptType.CONFIRM_CONTINUE
            AttemptRole.REPLAY -> AttemptType.REPLAY
            AttemptRole.BACKTEST -> AttemptType.BACKTEST
        }

        // 指令 6.1-b.5: Journal 严格只读 Snapshot
        val riskDecisionStr: String
        val riskReason: String?

        if (attempt.role == AttemptRole.REPLAY || attempt.role == AttemptRole.CONFIRM_CONTINUE) {
            riskDecisionStr = if (snapshot.riskResult == GateResult.ALLOW) "PASS" else "DENY"
            riskReason = if (snapshot.riskResult == GateResult.DENY) "Original risk denial" else null
        } else {
            riskDecisionStr = if (decision.riskResult == GateResult.ALLOW) "PASS" else "DENY"
            riskReason = if (decision.riskResult == GateResult.DENY && decision.finalResult is DecisionResult.Blocked && decision.finalResult.reason == BlockedReason.RISK_DENIED) {
                decision.finalResult.message
            } else {
                null
            }
        }

        val humanStatus = when {
            attempt.role == AttemptRole.REPLAY -> HumanConfirmationStatus.SKIPPED
            result == "WAITING_CONFIRMATION" -> HumanConfirmationStatus.REQUIRED
            attempt.role == AttemptRole.CONFIRM_CONTINUE -> HumanConfirmationStatus.CONSUMED
            else -> HumanConfirmationStatus.SKIPPED
        }

        val userFacing = if (result == "BLOCKED" || result == "FAILED") {
            UserFacingReasonMapper.fromBlockedReason(blockedReason, failureReason)
        } else if (result == "ALLOWED") {
            UserFacingReason.Success
        } else if (result == "WAITING_CONFIRMATION") {
            UserFacingReason.WaitingConfirmation
        } else {
            UserFacingReason.Unknown
        }

        val journal = ExecutionJournal(
            attemptId = attempt.id,
            strategyId = strategy.strategyId,
            strategyVersion = strategy.version,
            strategyFingerprint = strategy.fingerprint,
            apiState = snapshot.apiState,
            licenseStatus = snapshot.licenseStatus,
            requiresHumanConfirmation = snapshot.requiresHumanConfirmation,
            apiFingerprint = snapshot.apiFingerprint,
            role = attempt.role,
            riskSnapshotId = risk.id,
            riskDecision = riskDecisionStr,
            licenseResult = decision.licenseResult,
            riskResult = decision.riskResult,
            confirmationResult = decision.confirmationResult,
            snapshotId = snapshot.id,
            gateDecision = gateDecision,
            deterministic = snapshot.deterministic,
            humanConfirmationStatus = humanStatus,
            confirmationTokenId = tokenId,
            originalAttemptId = attempt.originalAttemptId,
            parentAttemptId = attempt.parentAttemptId,
            attemptType = attemptType,
            executionResult = outcome,
            blockedReason = blockedReason,
            failureReason = failureReason ?: riskReason,
            reason = userFacing,
            timestamp = timeProvider.now()
        )

        // 指令 6.2-b & 6.3-E2: 统一 Logcat [JOURNAL]
        // 指令 7.2: 记录结构化 Reason
        val sourceStr = if (snapshot.id != null) "SNAPSHOT(${snapshot.id.toString().take(6)})" else "REALTIME"
        Log.i(TAG, "[JOURNAL] attemptId=${journal.attemptId} snapshotId=${journal.snapshotId} gateDecision=${journal.gateDecision} executionResult=${journal.executionResult} deterministic=${journal.deterministic} userFacingReason=${journal.reason} source=$sourceStr")

        journalRepository.append(journal)
    }
}
