package com.jqlh.lee.app.domain.model

import com.jqlh.lee.app.domain.executor.TradeExecutionMode
import java.util.UUID

/**
 * 策略运行实例模型。
 * 指令 7.3-C: 支持多策略并行展示与精确停止。
 */
data class StrategyInstance(
    val attemptId: UUID,
    val symbol: String,
    val side: StrategySignal,
    val mode: TradeExecutionMode,
    val leverage: Int,
    val size: String,
    val entryPrice: Double = 0.0,
    val status: StrategyInstanceStatus = StrategyInstanceStatus.RUNNING,
    val createdAt: Long
)

enum class StrategyInstanceStatus {
    RUNNING,
    STOPPED
}
