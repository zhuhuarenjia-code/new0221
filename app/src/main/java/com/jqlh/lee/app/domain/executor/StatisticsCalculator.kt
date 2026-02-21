package com.jqlh.lee.app.domain.executor

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * 交易统计计算器。
 * 职责：纯函数，100% 由 ExecutionHistory 事实列表推导统计结果。
 */
object StatisticsCalculator {

    private data class Trade(
        val entryPrice: Double,
        val exitPrice: Double,
        val quantity: Double,
        val side: String, // LONG / SHORT
        val pnl: Double,
        val exitTime: Long
    )

    private data class OpenPosition(
        val entryPrice: Double,
        val quantity: Double,
        val side: String
    )

    fun calculate(
        executions: List<ExecutionRecord>,
        initialCapital: Double
    ): StatisticsSnapshot {
        // 1. 过滤并排序事实
        val terminalExecutions = executions.filter { it.status == ExecutionStatus.EXECUTED }
            .sortedBy { it.createdAt }

        if (terminalExecutions.isEmpty()) {
            return StatisticsSnapshot(endingEquity = initialCapital)
        }

        // 2. 重建交易历史 (Match Entry/Exit)
        val trades = mutableListOf<Trade>()
        val openPositions = mutableMapOf<String, OpenPosition>() // symbol -> position

        for (record in terminalExecutions) {
            val symbol = record.symbol
            when (record.signalType) {
                "LONG", "SHORT" -> {
                    // 如果已经有仓位，简单覆盖（模拟减仓/加仓在当前 Phase 不考虑，按单一仓位处理）
                    openPositions[symbol] = OpenPosition(
                        entryPrice = record.price,
                        quantity = record.quantity,
                        side = record.signalType
                    )
                }
                "CLOSE" -> {
                    val pos = openPositions.remove(symbol)
                    if (pos != null) {
                        val pnl = if (pos.side == "LONG") {
                            (record.price - pos.entryPrice) * pos.quantity
                        } else {
                            (pos.entryPrice - record.price) * pos.quantity
                        }
                        trades.add(Trade(
                            entryPrice = pos.entryPrice,
                            exitPrice = record.price,
                            quantity = pos.quantity,
                            side = pos.side,
                            pnl = pnl,
                            exitTime = record.createdAt
                        ))
                    }
                }
            }
        }

        // 3. 计算基础指标
        val totalTradesCount = trades.size
        val winTrades = trades.filter { it.pnl > 0 }
        val lossTrades = trades.filter { it.pnl < 0 }

        val winRate = if (totalTradesCount > 0) winTrades.size.toDouble() / totalTradesCount else 0.0
        val totalPnL = trades.sumOf { it.pnl }

        // 4. Profit Factor
        val totalWinPnL = winTrades.sumOf { it.pnl }
        val totalLossPnL = abs(lossTrades.sumOf { it.pnl })
        val profitFactor = if (totalLossPnL > 0) totalWinPnL / totalLossPnL else if (totalWinPnL > 0) Double.POSITIVE_INFINITY else null

        // 5. Equity Curve & Max Drawdown
        var currentEquity = initialCapital
        var maxEquity = initialCapital
        var maxDD = 0.0

        for (trade in trades) {
            currentEquity += trade.pnl
            if (currentEquity > maxEquity) {
                maxEquity = currentEquity
            }
            val dd = if (maxEquity > 0) (maxEquity - currentEquity) / maxEquity else 0.0
            if (dd > maxDD) {
                maxDD = dd
            }
        }

        // 6. Annualized Return
        var annualizedReturn: Double? = null
        if (trades.isNotEmpty()) {
            val firstTime = terminalExecutions.first().createdAt
            val lastTime = terminalExecutions.last().createdAt
            val durationMillis = lastTime - firstTime
            val daysBetween = durationMillis.toDouble() / (1000 * 60 * 60 * 24)

            if (daysBetween > 0 && initialCapital > 0) {
                val totalReturnRate = currentEquity / initialCapital
                // Formula: (ending / starting) ^ (365 / days) - 1
                annualizedReturn = totalReturnRate.pow(365.0 / max(daysBetween, 0.01)) - 1.0
            }
        }

        // 7. Consecutive Wins/Losses
        var maxWins = 0
        var maxLosses = 0
        var currentWins = 0
        var currentLosses = 0

        for (trade in trades) {
            if (trade.pnl > 0) {
                currentWins++
                currentLosses = 0
                if (currentWins > maxWins) maxWins = currentWins
            } else if (trade.pnl < 0) {
                currentLosses++
                currentWins = 0
                if (currentLosses > maxLosses) maxLosses = currentLosses
            }
        }

        return StatisticsSnapshot(
            totalTrades = totalTradesCount,
            winRate = winRate,
            totalPnL = totalPnL,
            maxDrawdown = maxDD,
            profitFactor = profitFactor,
            annualizedReturn = annualizedReturn,
            maxConsecutiveWins = maxWins,
            maxConsecutiveLosses = maxLosses,
            endingEquity = currentEquity
        )
    }
}
