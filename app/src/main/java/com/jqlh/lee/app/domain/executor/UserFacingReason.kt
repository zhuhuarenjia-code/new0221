package com.jqlh.lee.app.domain.executor

/**
 * 用户级判定说明模型。
 * Phase 7.5: 重构为 Sealed Class 以支持 polymorphic 序列化与持久化恢复。
 */
sealed class UserFacingReason {
    abstract val displayText: String

    /**
     * 由策略信号触发。
     */
    data class Signal(
        val signalName: String
    ) : UserFacingReason() {
        override val displayText = "Signal: $signalName"
    }

    /**
     * 由止损触发。
     */
    data class StopLoss(
        val percent: Double
    ) : UserFacingReason() {
        override val displayText = "Stop Loss: ${percent}%"
    }

    /**
     * 由止盈触发。
     */
    data class TakeProfit(
        val percent: Double
    ) : UserFacingReason() {
        override val displayText = "Take Profit: ${percent}%"
    }

    /**
     * 人工手动触发。
     */
    data class Manual(
        val note: String
    ) : UserFacingReason() {
        override val displayText = note
    }

    // --- 兼容性旧有状态 (Legacy Support) ---

    object Success : UserFacingReason() {
        override val displayText = "执行成功"
    }

    object WaitingConfirmation : UserFacingReason() {
        override val displayText = "待人工核准"
    }

    object DeniedHard : UserFacingReason() {
        override val displayText = "硬性安全拦截"
    }

    object DeniedRisk : UserFacingReason() {
        override val displayText = "风控策略拦截"
    }

    object ReplayNotAllowed : UserFacingReason() {
        override val displayText = "无法回放"
    }

    object ReplayReady : UserFacingReason() {
        override val displayText = "回放已就绪"
    }

    object EnvRestricted : UserFacingReason() {
        override val displayText = "执行环境受限"
    }

    object Unknown : UserFacingReason() {
        override val displayText = "执行状态未知"
    }

    override fun toString(): String = displayText
}
