package com.jqlh.lee.app.domain.executor

/**
 * 执行结局枚举。
 * 指令 6.3-E1: 强约束枚举。
 */
enum class ExecutionOutcome {
    ALLOWED,
    BLOCKED,
    BLOCKED_SOFT,
    WAITING_CONFIRMATION,
    FAILED_EXECUTION,
    STRATEGY_STOPPED
}

/**
 * 快照状态。
 * 指令 6.3-B1.
 */
enum class SnapshotStatus {
    FROZEN,
    NOT_FROZEN
}

/**
 * 快照来源。
 * 指令 6.3-B1.
 */
enum class SnapshotSource {
    REALTIME,
    SNAPSHOT
}

/**
 * Attempt 类型。
 * 指令 6.3-C1.
 */
enum class AttemptType {
    USER,
    REPLAY,
    CONFIRM_CONTINUE,
    BACKTEST
}

/**
 * 人工确认状态。
 * 指令 6.3-E1.
 */
enum class HumanConfirmationStatus {
    REQUIRED,
    CONSUMED,
    SKIPPED
}

/**
 * 重放完整性信息。
 * 指令 6.3-B2.
 */
data class ReplayIntegrity(
    val deterministic: Boolean,
    val snapshotFullyApplied: Boolean,
    val dataIntegrity: Boolean = true
)
