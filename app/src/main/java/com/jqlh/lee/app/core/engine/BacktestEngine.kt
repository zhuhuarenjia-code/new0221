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
    private var lastAccountState: AccountState = AccountState(initialBalance, initialBalance, BigDecimal.ZERO, BigDecimal.ZERO)

    fun runBacktest(klines: List<Kline>): BacktestResult {
        tradeRepository.clear()
        currentBalance = initialBalance
        currentPosition = null
        lastAccountState = AccountState(initialBalance, initialBalance, BigDecimal.ZERO, BigDecimal.ZERO)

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

            // Update account state at the end of each kline processing
            lastAccountState = updateAccountState(kline.close)
        }

        return calculateStatistics()
    }

    private fun updateAccountState(currentPrice: BigDecimal): AccountState {
        val marginUsed = currentPosition?.let { it.entryPrice.multiply(it.quantity) } ?: BigDecimal.ZERO
        val unrealized = currentPosition?.let { pos ->
            if (pos.direction == Direction.LONG) {
                (currentPrice.subtract(pos.entryPrice)).multiply(pos.quantity)
            } else {
                (pos.entryPrice.subtract(currentPrice)).multiply(pos.quantity)
            }
        } ?: BigDecimal.ZERO
        val equity = currentBalance.add(marginUsed).add(unrealized)

        return AccountState(
            balance = currentBalance,
            equity = equity,
            marginUsed = marginUsed,
            unrealizedPnL = unrealized
        )
    }

    private fun executeSignal(signal: StrategySignal, kline: Kline) {
        val price = kline.open
        val timestamp = kline.timestamp

        when (signal.type) {
            SignalType.OPEN_LONG -> {
                if (currentPosition == null) {
                    val quantity = currentBalance.divide(price, 8, RoundingMode.DOWN)
                    if (quantity > BigDecimal.ZERO) {
                        val requiredMargin = price.multiply(quantity)
                        currentBalance = currentBalance.subtract(requiredMargin)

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
                        val requiredMargin = price.multiply(quantity)
                        currentBalance = currentBalance.subtract(requiredMargin)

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
                    val requiredMargin = pos.entryPrice.multiply(pos.quantity)
                    val pnl = if (pos.direction == Direction.LONG) {
                        (price.subtract(pos.entryPrice)).multiply(pos.quantity)
                    } else {
                        (pos.entryPrice.subtract(price)).multiply(pos.quantity)
                    }

                    currentBalance = currentBalance.add(requiredMargin).add(pnl)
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

        val finalEquity = lastAccountState.equity
        val totalRoi = if (initialBalance > BigDecimal.ZERO) {
            finalEquity.subtract(initialBalance).divide(initialBalance, 4, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO

        if (trades.isEmpty()) {
            return BacktestResult(0, totalRoi, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, emptyList())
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
        } else BigDecimal.ONE

        val profitLossRatio = if (avgLoss > BigDecimal.ZERO) {
            avgProfit.divide(avgLoss, 4, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO

        // Max Drawdown calculation (using equity peaks)
        // For simplicity in backtest, we can calculate it from round trip equity or at each kline.
        // Let's stick to a simple version for now.
        var maxBalance = initialBalance
        var currentRunningBalance = initialBalance
        var maxDd = BigDecimal.ZERO

        for (pnl in roundTrips) {
            currentRunningBalance = currentRunningBalance.add(pnl)
            if (currentRunningBalance > maxBalance) {
                maxBalance = currentRunningBalance
            }
            if (maxBalance > BigDecimal.ZERO) {
                val dd = maxBalance.subtract(currentRunningBalance).divide(maxBalance, 4, RoundingMode.HALF_UP)
                if (dd > maxDd) {
                    maxDd = dd
                }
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

    fun getAccountState(): AccountState = lastAccountState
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
