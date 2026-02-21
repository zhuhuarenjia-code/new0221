package com.jqlh.lee.app.domain.executor

import android.util.Log
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyDefinition
import com.jqlh.lee.app.util.DebugConfig

/**
 * 判定结果。
 */
sealed class DecisionResult {
    object Allowed : DecisionResult()
    object NeedConfirmation : DecisionResult()
    data class Blocked(val reason: BlockedReason, val message: String) : DecisionResult()

    // 指令 5.3: 用于 RiskSnapshot 初始化，表示尚未做出决策
    object Undecided : DecisionResult()
}

/**
 * 收集的外部闸口信号输入。
 * 指令 6.1：解耦信号收集与判定逻辑。
 */
data class GateSignals(
    val safetyDecision: GateDecision = GateDecision.ALLOW,
    val confirmationToken: HumanConfirmationToken? = null,
    val riskDecision: RiskDecision? = null
)

/**
 * 带有子闸口结果的决策封装。
 */
data class GuardedDecision(
    val finalResult: DecisionResult,
    val licenseResult: GateResult,
    val riskResult: GateResult,
    val confirmationResult: GateResult,
    val reason: UserFacingReason = UserFacingReason.Unknown
)

/**
 * 受保护的决策引擎。
 * 指令 5.3：升级为 Role Awareness 和血缘语义感知。
 */
object GuardedDecisionEngine {

    private const val TAG = "GuardedDecisionEngine"

    /**
     * 根据快照和环境上下文做出决策。
     * 指令 5.3.1: 必须通过 AttemptContext 获取元数据。
     */
    /**
     * 根据快照和外部信号做出决策。
     * 指令 6.1: 使用 GateSignals 替代散列参数。
     * 指令 S7-03: 使用 TimeProvider。
     */
    fun decide(
        attempt: ExecutionAttempt,
        signals: GateSignals,
        timeProvider: com.jqlh.lee.app.domain.util.TimeProvider = com.jqlh.lee.app.domain.util.SystemTimeProvider()
    ): GuardedDecision {
        val context = AttemptContext.fromAttempt(attempt)
        val snapshot = attempt.gateSnapshot
        val signal = attempt.signal
        val strategy = attempt.strategyDefinition

        // 指令 5.3.3: Replay Safety (必须在冻结判定之前，因为 mode 是运行时约束而非逻辑事实)
        if (context.role == AttemptRole.REPLAY && context.mode == TradeExecutionMode.REAL) {
            val blockedReason = BlockedReason.REPLAY_DENIED_HARD_GATE
            return GuardedDecision(
                finalResult = DecisionResult.Blocked(blockedReason, "Replay execution is forbidden in REAL mode"),
                licenseResult = snapshot.licenseResult,
                riskResult = snapshot.riskResult,
                confirmationResult = snapshot.confirmationResult,
                reason = UserFacingReasonMapper.fromBlockedReason(blockedReason)
            )
        }

        // 指令 6.1-b.3: 如果快照已冻结，直接应用快照决策，禁止再次判定
        if (snapshot.frozen && snapshot.id != null && snapshot.gateDecision != GateResult.PENDING) {
            val decisionResult = when (snapshot.gateDecision) {
                GateResult.ALLOW -> DecisionResult.Allowed
                GateResult.DENY -> DecisionResult.Blocked(BlockedReason.REPLAY_ORIGINAL_GATE_NOT_PASSED, "Frozen snapshot denied")
                GateResult.SKIP -> DecisionResult.Allowed
                GateResult.PENDING -> DecisionResult.Undecided
            }

            // 指令 7.2: 优先使用快照中的 Reason，否则根据结果映射
            val snapshotReason = if (snapshot.reason != UserFacingReason.Unknown) {
                snapshot.reason
            } else {
                when (decisionResult) {
                    is DecisionResult.Allowed -> UserFacingReason.Success
                    is DecisionResult.Blocked -> UserFacingReasonMapper.fromBlockedReason(decisionResult.reason)
                    else -> UserFacingReason.Unknown
                }
            }

            return GuardedDecision(
                finalResult = decisionResult,
                licenseResult = snapshot.licenseResult,
                riskResult = snapshot.riskResult,
                confirmationResult = snapshot.confirmationResult,
                reason = snapshotReason
            )
        }

        var licenseRes = snapshot.licenseResult
        var riskRes = snapshot.riskResult
        var confirmationRes = snapshot.confirmationResult

        fun blocked(blockedReason: BlockedReason, msg: String): GuardedDecision {
            return GuardedDecision(
                finalResult = DecisionResult.Blocked(blockedReason, msg),
                licenseResult = licenseRes,
                riskResult = riskRes,
                confirmationResult = confirmationRes,
                reason = UserFacingReasonMapper.fromBlockedReason(blockedReason, msg)
            )
        }

        // 1. 角色感知与血缘校验 (指令 5.3.2)
        when (context.role) {
            AttemptRole.USER, AttemptRole.BACKTEST -> {
                // USER/BACKTEST 首次执行永远允许进入 Gate 链（无 originalId 校验）
            }

            AttemptRole.CONFIRM_CONTINUE -> {
                // 校验 originalAttemptId 必须存在且有效
                if (context.originalAttemptId == null) {
                    return blocked(BlockedReason.CONFIRM_ATTEMPT_NOT_MATCH_ORIGINAL, "Original attempt ID missing")
                }
            }

            AttemptRole.REPLAY -> {
                // 校验 originalAttemptId 必须存在
                if (context.originalAttemptId == null) {
                    return blocked(BlockedReason.REPLAY_ORIGINAL_ATTEMPT_NOT_FOUND, "Original attempt ID missing in replay")
                }

                // 指令 5.4.1: 决定论之门 - 必须 PASS
                if (!strategy.isDeterministic) {
                    return blocked(BlockedReason.REPLAY_NOT_DETERMINISTIC, "Strategy ${strategy.strategyId} is not deterministic")
                }

                // Replay Safety (指令 5.3.3)
                if (context.mode == TradeExecutionMode.REAL) {
                    return blocked(BlockedReason.REPLAY_DENIED_HARD_GATE, "Replay execution is forbidden in REAL mode")
                }

                // 指令 5.4.4: 校验 Snapshot 完整性
                if (snapshot.licenseResult == GateResult.PENDING || snapshot.riskResult == GateResult.PENDING) {
                    return blocked(BlockedReason.REPLAY_SNAPSHOT_MISSING, "Original gate results missing in snapshot")
                }

                // 指令 5.4.4: 校验原始结果是否通过
                if (snapshot.licenseResult == GateResult.DENY) {
                    return blocked(BlockedReason.REPLAY_ORIGINAL_GATE_NOT_PASSED, "Original License Gate denied")
                }
                if (snapshot.riskResult == GateResult.DENY) {
                    return blocked(BlockedReason.REPLAY_ORIGINAL_GATE_NOT_PASSED, "Original Risk Gate denied")
                }
            }
        }

        // 2. 闸口适用矩阵执行 (指令 5.3.3 & 5.4.3)
        if (context.role == AttemptRole.USER || context.role == AttemptRole.CONFIRM_CONTINUE || context.role == AttemptRole.BACKTEST) {
            // USER, CONFIRM_CONTINUE 或 BACKTEST：执行核心准入逻辑
            // API Gate
            if (snapshot.apiState != ApiVerificationState.VERIFIED) {
                val message = if (snapshot.apiState == ApiVerificationState.INVALID) "API invalid" else "API not verified"
                return blocked(BlockedReason.API_NOT_VERIFIED, message)
            }

            // License Gate
            if (snapshot.licenseStatus.isActive || DebugConfig.isLicenseBypassEnabled()) {
                licenseRes = GateResult.ALLOW
            } else {
                licenseRes = GateResult.DENY
                return blocked(BlockedReason.LICENSE_EXPIRED, "License is ${snapshot.licenseStatus}")
            }

            // Risk Gate (指令 6.1: 使用预评估的信号)
            val riskDecision = signals.riskDecision ?: RiskGateEvaluator.evaluate(
                signal = signal,
                snapshot = attempt.riskSnapshot,
                gateSnapshot = snapshot
            )
            if (riskDecision is RiskDecision.PASS) {
                riskRes = GateResult.ALLOW
            } else {
                riskRes = GateResult.DENY
                return blocked(BlockedReason.RISK_DENIED, (riskDecision as RiskDecision.DENY).reason)
            }
        } else if (context.role == AttemptRole.REPLAY) {
            // REPLAY 角色：复用 Snapshot 结果，不进行实时评估 (指令 5.4.3)
            if (snapshot.apiState != ApiVerificationState.VERIFIED) {
                return blocked(BlockedReason.API_NOT_VERIFIED, "Original API state was not VERIFIED")
            }
            // License/Risk 已在校验阶段通过
        }

        // --- Safety Gate (通用) ---
        if (signals.safetyDecision == GateDecision.DENY) {
            return blocked(BlockedReason.SAFETY_DENIED, "Safety gate denied execution")
        }

        // --- Confirmation Gate (仅限 CONFIRM_CONTINUE 或 USER 触发 NeedConfirmation) ---
        if (context.role == AttemptRole.CONFIRM_CONTINUE) {
            val token = signals.confirmationToken
            if (token == null) {
                return blocked(BlockedReason.CONFIRMATION_MISSING, "Confirmation token missing")
            }

            if (token.attemptId != context.originalAttemptId) {
                return blocked(BlockedReason.CONFIRM_ATTEMPT_NOT_MATCH_ORIGINAL, "Token does not match original USER attempt")
            }

            if (token.consumed) {
                 return blocked(BlockedReason.CONFIRMATION_ALREADY_USED, "Confirmation token already consumed")
            }

            if (timeProvider.now() > token.expiresAt) {
                return blocked(BlockedReason.CONFIRMATION_EXPIRED, "Token expired")
            }

            if (token.signalHash != signal.hash()) {
                return blocked(BlockedReason.SIGNAL_MISMATCH, "Signal hash mismatch")
            }

            if (token.strategyFingerprint != strategy.fingerprint) {
                return blocked(BlockedReason.FINGERPRINT_MISMATCH, "Strategy fingerprint mismatch")
            }
            confirmationRes = GateResult.ALLOW
        } else if (context.role == AttemptRole.USER) {
            if (snapshot.requiresHumanConfirmation) {
                // 指令 5.4.1.2: USER 角色永远强制进入 NeedConfirmation (由 Executor 负责创建 token 并返回)
                confirmationRes = GateResult.PENDING
                return GuardedDecision(
                    finalResult = DecisionResult.NeedConfirmation,
                    licenseResult = licenseRes,
                    riskResult = riskRes,
                    confirmationResult = confirmationRes,
                    reason = UserFacingReason.WaitingConfirmation
                )
            } else {
                confirmationRes = GateResult.SKIP
            }
        } else if (context.role == AttemptRole.BACKTEST) {
            // BACKTEST 模式通常跳过人工确认
            confirmationRes = GateResult.SKIP
        } else if (context.role == AttemptRole.REPLAY) {
            // 指令 5.4.3: 确认门 直接跳过
            confirmationRes = GateResult.SKIP
        }

        return GuardedDecision(
            finalResult = DecisionResult.Allowed,
            licenseResult = licenseRes,
            riskResult = riskRes,
            confirmationResult = confirmationRes,
            reason = UserFacingReason.Success
        )
    }
}
