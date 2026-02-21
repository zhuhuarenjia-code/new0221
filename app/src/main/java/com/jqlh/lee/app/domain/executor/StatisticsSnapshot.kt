package com.jqlh.lee.app.domain.executor

/**
 * 交易统计快照（纯事实推导）。
 * Phase 7.5-Stats-Restore: 100% 由 ExecutionHistory 推导。
 */
data class StatisticsSnapshot(
    val totalTrades: Int = 0,
    val winRate: Double = 0.0,
    val totalPnL: Double = 0.0,
    val maxDrawdown: Double = 0.0,
    val profitFactor: Double? = null,
    val annualizedReturn: Double? = null,
    val maxConsecutiveWins: Int = 0,
    val maxConsecutiveLosses: Int = 0,
    val endingEquity: Double = 0.0
)
