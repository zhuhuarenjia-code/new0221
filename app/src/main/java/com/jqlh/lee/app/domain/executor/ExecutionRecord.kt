package com.jqlh.lee.app.domain.executor

import java.util.UUID

/**
 * 交易执行模式。
 */
enum class TradeExecutionMode {
    /**
     * 实盘模式：调用真实的交易所接口。
     */
    REAL,

    /**
     * 模拟模式：执行所有安全逻辑但不发起网络请求。
     */
    PAPER
}

/**
 * 交易执行记录的状态。
 */
enum class ExecutionStatus {
    /**
     * 初始状态。
     */
    INIT,

    /**
     * 已执行（实盘下单成功或模拟下单成功）。
     */
    EXECUTED,

    /**
     * 硬性闸口拒绝（API 或 License 校验未通过）。
     */
    DENIED_HARD_GATE,

    /**
     * 需要人工确认（软性闸口）。
     */
    CONFIRMATION_REQUIRED,

    /**
     * 执行失败（网络异常、代码错误等）。
     */
    FAILED;

    fun toOutcome(): ExecutionOutcome = when(this) {
        EXECUTED -> ExecutionOutcome.ALLOWED
        DENIED_HARD_GATE -> ExecutionOutcome.BLOCKED
        CONFIRMATION_REQUIRED -> ExecutionOutcome.WAITING_CONFIRMATION
        FAILED -> ExecutionOutcome.FAILED_EXECUTION
        else -> ExecutionOutcome.FAILED_EXECUTION
    }
}

/**
 * 交易执行记录（不可变）。
 * 指令 3.1.1：用于实现 Execution Observability。
 */
data class ExecutionRecord(
    val attemptId: UUID,
    val id: String, // Phase 7.5 Mandatory
    val symbol: String = "", // Phase 7.5: 补全币种语义
    val createdAt: Long,
    val time: Long, // Phase 7.5 Mandatory
    val signalHash: String,
    val signalType: String,
    val signalVersion: Int,
    val gateSummary: String,
    val executionMode: TradeExecutionMode,
    val role: AttemptRole,
    val status: ExecutionStatus,
    val failureReason: String? = null,
    val originalAttemptId: UUID? = null,
    val parentAttemptId: UUID? = null,
    val isDeterministic: Boolean? = null,

    // 指令 5.4.2: 持久化闸口判定结果，用于 REPLAY 复用
    val licenseResult: GateResult = GateResult.PENDING,
    val riskResult: GateResult = GateResult.PENDING,
    val confirmationResult: GateResult = GateResult.PENDING,

    // 指令 6.2: 可视化与审计增强字段
    val gateDecision: GateResult = GateResult.PENDING,
    val gateSource: SnapshotSource = SnapshotSource.REALTIME,
    val snapshotId: UUID? = null,
    val snapshotStatus: SnapshotStatus = SnapshotStatus.NOT_FROZEN,

    // 指令 6.3-C1: 明确 Attempt 类型
    val attemptType: AttemptType = AttemptType.USER,

    // 指令 6.3-B2: 重放完整性
    val replayIntegrity: ReplayIntegrity? = null,

    // 指令 6.3-E1: 强约束枚举
    val humanConfirmationStatus: HumanConfirmationStatus = HumanConfirmationStatus.SKIPPED,

    // 指令 S7-04: 信号来源追踪
    val signalSourceHash: String? = null,

    // Phase 7.2/7.5: 用户级判定说明 (强制重构为 reason)
    val reason: UserFacingReason = UserFacingReason.Unknown,

    // Phase 7.3-D: 记录执行价格
    val executionPrice: Double? = null,
    val price: Double = 0.0, // Phase 7.5 Mandatory
    val quantity: Double = 0.0 // Phase 7.5 Mandatory
)
