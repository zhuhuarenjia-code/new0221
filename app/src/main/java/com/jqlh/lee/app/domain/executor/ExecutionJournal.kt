package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.license.LicenseStatus
import java.util.UUID

/**
 * 执行日志（不可变）。
 * 指令 4.2.1：用于实现 Execution Journal，提供完整的执行审计能力。
 */
data class ExecutionJournal(
    val attemptId: UUID,

    // Strategy Details
    val strategyId: String,
    val strategyVersion: Int,
    val strategyFingerprint: String,

    // Gate Details (Frozen in Snapshot)
    val apiState: ApiVerificationState,
    val licenseStatus: LicenseStatus,
    val requiresHumanConfirmation: Boolean,
    val apiFingerprint: String?,
    val role: AttemptRole,
    val riskSnapshotId: UUID,
    val riskDecision: String,

    // 指令 5.4.2: 闸口结果持久化
    val licenseResult: GateResult = GateResult.PENDING,
    val riskResult: GateResult = GateResult.PENDING,
    val confirmationResult: GateResult = GateResult.PENDING,

    // 指令 6.2: 审计字段增强
    val snapshotId: UUID? = null,
    val gateDecision: GateResult = GateResult.PENDING,
    val deterministic: Boolean = true,

    // 指令 6.3-E1: 强约束枚举
    val humanConfirmationStatus: HumanConfirmationStatus,

    // Confirmation details
    val confirmationTokenId: UUID?,
    val originalAttemptId: UUID?,
    val parentAttemptId: UUID?,

    // 指令 6.3-C1: 明确 Attempt 类型
    val attemptType: AttemptType,

    // Result details
    // 指令 6.3-A1 & E1: 使用强约束枚举
    val executionResult: ExecutionOutcome,
    val blockedReason: BlockedReason?,
    val failureReason: String?,

    // Phase 7.2/7.5: 用户级判定说明 (强制重构为 reason)
    val reason: UserFacingReason = UserFacingReason.Unknown,

    val timestamp: Long
)
