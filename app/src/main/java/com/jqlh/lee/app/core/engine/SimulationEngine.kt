package com.jqlh.lee.app.core.engine

import com.jqlh.lee.app.core.model.*
import com.jqlh.lee.app.core.strategy.Strategy
import com.jqlh.lee.app.core.strategy.StrategySignal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

class SimulationEngine(
    private val strategy: Strategy,
    private val initialBalance: BigDecimal = BigDecimal("10000.00")
) {
    private val _account = MutableStateFlow(SimulationAccount(initialBalance, BigDecimal.ZERO, emptyList(), emptyList()))
    val account: StateFlow<SimulationAccount> = _account.asStateFlow()

    private val _equityHistory = MutableStateFlow<List<EquityPoint>>(emptyList())
    val equityHistory: StateFlow<List<EquityPoint>> = _equityHistory.asStateFlow()

    private var currentBalance = initialBalance
    private var currentPosition: Position? = null
    private val tradeHistory = mutableListOf<Trade>()
    private val symbol = "BTCUSDT"

    private var pendingSignal: StrategySignal? = null

    fun onNewKline(kline: Kline) {
        // 1. Execute pending signal at open
        if (pendingSignal != null && pendingSignal!!.type != SignalType.NONE) {
            executeSignal(pendingSignal!!, kline.open, kline.timestamp)
            strategy.onPositionUpdate(currentPosition)
            pendingSignal = null
        }

        // 2. Feed kline to strategy if closed
        if (kline.isClosed) {
            strategy.onNewKline(kline)
            pendingSignal = strategy.getSignal()
        }

        // 3. Update account and equity
        updateState(kline.close, kline.timestamp)
    }

    private fun executeSignal(signal: StrategySignal, price: BigDecimal, timestamp: Long) {
        when (signal.type) {
            SignalType.OPEN_LONG -> {
                if (currentPosition == null) {
                    val quantity = currentBalance.divide(price, 8, RoundingMode.DOWN)
                    if (quantity > BigDecimal.ZERO) {
                        val requiredMargin = price.multiply(quantity)
                        currentBalance = currentBalance.subtract(requiredMargin)

                        val pos = Position(symbol, Direction.LONG, price, quantity, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, timestamp)
                        currentPosition = pos
                        tradeHistory.add(Trade(UUID.randomUUID().toString(), symbol, OrderSide.BUY, price, quantity, timestamp))
                    }
                }
            }
            SignalType.OPEN_SHORT -> {
                if (currentPosition == null) {
                    val quantity = currentBalance.divide(price, 8, RoundingMode.DOWN)
                    if (quantity > BigDecimal.ZERO) {
                        val requiredMargin = price.multiply(quantity)
                        currentBalance = currentBalance.subtract(requiredMargin)

                        val pos = Position(symbol, Direction.SHORT, price, quantity, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, timestamp)
                        currentPosition = pos
                        tradeHistory.add(Trade(UUID.randomUUID().toString(), symbol, OrderSide.SELL, price, quantity, timestamp))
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
                    tradeHistory.add(Trade(UUID.randomUUID().toString(), symbol, side, price, pos.quantity, timestamp))
                    currentPosition = null
                }
            }
            SignalType.NONE -> {}
        }
    }

    private fun updateState(currentPrice: BigDecimal, timestamp: Long) {
        val marginUsed = currentPosition?.let { it.entryPrice.multiply(it.quantity) } ?: BigDecimal.ZERO
        val unrealized = currentPosition?.let { pos ->
            if (pos.direction == Direction.LONG) {
                (currentPrice.subtract(pos.entryPrice)).multiply(pos.quantity)
            } else {
                (pos.entryPrice.subtract(currentPrice)).multiply(pos.quantity)
            }
        } ?: BigDecimal.ZERO

        val equity = currentBalance.add(marginUsed).add(unrealized)

        _account.value = SimulationAccount(
            balance = currentBalance,
            marginUsed = marginUsed,
            openPositions = if (currentPosition != null) listOf(currentPosition!!) else emptyList(),
            tradeHistory = tradeHistory.toList()
        )

        val newHistory = _equityHistory.value.toMutableList()
        newHistory.add(EquityPoint(timestamp, equity))
        _equityHistory.value = newHistory
    }

    fun reset() {
        currentBalance = initialBalance
        currentPosition = null
        tradeHistory.clear()
        pendingSignal = null
        _account.value = SimulationAccount(initialBalance, BigDecimal.ZERO, emptyList(), emptyList())
        _equityHistory.value = emptyList()
    }
}
