package com.jqlh.lee.app.core.engine

import com.jqlh.lee.app.core.model.*
import com.jqlh.lee.app.core.repository.TradeRepository
import com.jqlh.lee.app.core.strategy.Strategy
import com.jqlh.lee.app.core.strategy.StrategySignal
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

class BacktestEngine(
    private val strategy: Strategy,
    private val tradeRepository: TradeRepository,
    private val initialBalance: BigDecimal = BigDecimal("10000.00")
) {
    private var currentBalance = initialBalance
    private var currentPosition: Position? = null
    private val symbol = "BTCUSDT"

    fun runBacktest(klines: List<Kline>): BacktestResult {
        tradeRepository.clear()
        currentBalance = initialBalance
        currentPosition = null

        var pendingSignal: StrategySignal? = null

        for (i in klines.indices) {
            val kline = klines[i]

            // Execute pending signal from previous kline at current kline's open
            if (pendingSignal != null && pendingSignal.type != SignalType.NONE) {
                executeSignal(pendingSignal, kline)
                strategy.onPositionUpdate(currentPosition)
                pendingSignal = null
            }

            if (kline.isClosed) {
                strategy.onNewKline(kline)
                pendingSignal = strategy.getSignal()
            }
        }

        return calculateStatistics()
    }

    private fun executeSignal(signal: StrategySignal, kline: Kline) {
        val price = kline.open
        val timestamp = kline.timestamp

        when (signal.type) {
            SignalType.OPEN_LONG -> {
                if (currentPosition == null) {
                    val quantity = currentBalance.divide(price, 8, RoundingMode.DOWN)
                    if (quantity > BigDecimal.ZERO) {
                        currentPosition = Position(
                            symbol = symbol,
                            direction = Direction.LONG,
                            entryPrice = price,
                            quantity = quantity,
                            leverage = BigDecimal.ONE,
                            unrealizedPnL = BigDecimal.ZERO,
                            realizedPnL = BigDecimal.ZERO,
                            openTime = timestamp
                        )
                        tradeRepository.appendTrade(Trade(UUID.randomUUID().toString(), symbol, OrderSide.BUY, price, quantity, timestamp))
                    }
                }
            }
            SignalType.OPEN_SHORT -> {
                if (currentPosition == null) {
                    val quantity = currentBalance.divide(price, 8, RoundingMode.DOWN)
                    if (quantity > BigDecimal.ZERO) {
                        currentPosition = Position(
                            symbol = symbol,
                            direction = Direction.SHORT,
                            entryPrice = price,
                            quantity = quantity,
                            leverage = BigDecimal.ONE,
                            unrealizedPnL = BigDecimal.ZERO,
                            realizedPnL = BigDecimal.ZERO,
                            openTime = timestamp
                        )
                        tradeRepository.appendTrade(Trade(UUID.randomUUID().toString(), symbol, OrderSide.SELL, price, quantity, timestamp))
                    }
                }
            }
            SignalType.CLOSE -> {
                currentPosition?.let { pos ->
                    val pnl = if (pos.direction == Direction.LONG) {
                        (price.subtract(pos.entryPrice)).multiply(pos.quantity)
                    } else {
                        (pos.entryPrice.subtract(price)).multiply(pos.quantity)
                    }

                    currentBalance = currentBalance.add(pnl)
                    val side = if (pos.direction == Direction.LONG) OrderSide.SELL else OrderSide.BUY
                    tradeRepository.appendTrade(Trade(UUID.randomUUID().toString(), symbol, side, price, pos.quantity, timestamp))
                    currentPosition = null
                }
            }
            SignalType.NONE -> {}
        }
    }

    private fun calculateStatistics(): BacktestResult {
        val trades = tradeRepository.getAllTrades()
        if (trades.isEmpty()) {
            return BacktestResult(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, emptyList())
        }

        // Each round trip is 2 trades (open and close)
        val roundTrips = mutableListOf<BigDecimal>()
        for (i in 0 until trades.size - 1 step 2) {
            val open = trades[i]
            val close = trades[i + 1]

            val pnl = if (open.side == OrderSide.BUY) { // LONG
                (close.price.subtract(open.price)).multiply(open.quantity)
            } else { // SHORT
                (open.price.subtract(close.price)).multiply(open.quantity)
            }
            roundTrips.add(pnl)
        }

        val totalProfit = roundTrips.fold(BigDecimal.ZERO) { acc, pnl -> acc.add(pnl) }
        val totalRoi = totalProfit.divide(initialBalance, 4, RoundingMode.HALF_UP)

        val winners = roundTrips.filter { it > BigDecimal.ZERO }
        val losers = roundTrips.filter { it < BigDecimal.ZERO }

        val winRate = if (roundTrips.isNotEmpty()) {
            BigDecimal(winners.size).divide(BigDecimal(roundTrips.size), 4, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO

        val avgProfit = if (winners.isNotEmpty()) {
            winners.fold(BigDecimal.ZERO) { acc, pnl -> acc.add(pnl) }.divide(BigDecimal(winners.size), 4, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO

        val avgLoss = if (losers.isNotEmpty()) {
            losers.fold(BigDecimal.ZERO) { acc, pnl -> acc.add(pnl) }.abs().divide(BigDecimal(losers.size), 4, RoundingMode.HALF_UP)
        } else BigDecimal.ONE // Avoid division by zero, or use a better way

        val profitLossRatio = if (avgLoss > BigDecimal.ZERO) {
            avgProfit.divide(avgLoss, 4, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO

        // Max Drawdown calculation
        var maxBalance = initialBalance
        var currentRunningBalance = initialBalance
        var maxDd = BigDecimal.ZERO

        for (pnl in roundTrips) {
            currentRunningBalance = currentRunningBalance.add(pnl)
            if (currentRunningBalance > maxBalance) {
                maxBalance = currentRunningBalance
            }
            val dd = maxBalance.subtract(currentRunningBalance).divide(maxBalance, 4, RoundingMode.HALF_UP)
            if (dd > maxDd) {
                maxDd = dd
            }
        }

        return BacktestResult(
            totalTrades = roundTrips.size,
            totalRoi = totalRoi,
            maxDrawdown = maxDd,
            winRate = winRate,
            profitLossRatio = profitLossRatio,
            trades = trades
        )
    }
}

data class BacktestResult(
    val totalTrades: Int,
    val totalRoi: BigDecimal,
    val maxDrawdown: BigDecimal,
    val winRate: BigDecimal,
    val profitLossRatio: BigDecimal,
    val trades: List<Trade>
) {
    fun printStatistics() {
        println("=== Backtest Statistics ===")
        println("Total Trades: $totalTrades")
        println("Total ROI: ${totalRoi.multiply(BigDecimal("100"))}%")
        println("Max Drawdown: ${maxDrawdown.multiply(BigDecimal("100"))}%")
        println("Win Rate: ${winRate.multiply(BigDecimal("100"))}%")
        println("Profit/Loss Ratio: $profitLossRatio")
        println("===========================")
    }
}
