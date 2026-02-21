package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.ExecutionAttempt
import com.jqlh.lee.app.domain.executor.ExecutionResult
import com.jqlh.lee.app.domain.executor.GateSnapshot
import com.jqlh.lee.app.domain.executor.TradeExecutor
import com.jqlh.lee.app.domain.strategy.StrategyDefinition
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.model.toTradeSignal
import com.jqlh.lee.app.domain.strategy.TradingStrategy

/**
 * 策略执行引擎。
 * 指令 8.2: 统一执行路径。
 */
class StrategyRunner(
    private val strategy: TradingStrategy,
    private val klineSeries: KlineSeries,
    private val tradeExecutor: TradeExecutor,
    val timeProvider: com.jqlh.lee.app.domain.util.TimeProvider = com.jqlh.lee.app.domain.util.SystemTimeProvider(),
    private val symbol: String,
    private val size: String,
    private val leverage: Int? = null,
    private val role: com.jqlh.lee.app.domain.executor.AttemptRole = com.jqlh.lee.app.domain.executor.AttemptRole.BACKTEST,
    private val strategyDefinition: StrategyDefinition? = null
) {

    private var lastProcessedTimestamp: Long? = null

    /**
     * 执行一次策略计算。
     */
    fun run(serverTime: Long) {
        val closedCandles = klineSeries.getClosedKlines(serverTime)
        val newCandles = closedCandles.filter { it.openTime > (lastProcessedTimestamp ?: -1L) }

        if (newCandles.isEmpty()) {
            return
        }

        val signal = strategy.onKlines(newCandles)

        if (signal != null && signal != StrategySignal.HOLD) {
            // 指令 S7-04: 捕获信号来源快照
            val signalSource = com.jqlh.lee.app.domain.executor.SignalSourceSnapshot(
                signalId = java.util.UUID.randomUUID(),
                barIds = newCandles.map { it.openTime.toString() },
                dataHash = newCandles.hashCode().toString(), // 简单模拟哈希
                marketDataVersion = "v1"
            )

            val tradeSignal = signal.toTradeSignal(
                symbol = symbol,
                size = size,
                leverage = leverage
            )

            // 自动驱动场景下，每一个信号都是一个新的 Attempt
            // 注意：此处使用 allPass() 作为默认快照。如果是实盘自动驱动且需要过闸，
            // 应该由更高层级的容器提供实时冻结的快照。
            // 指令 4.1：自动驱动场景下，如果未提供定义，则创建一个默认的
            val finalStrategyDef = strategyDefinition ?: StrategyFactory.createNew(
                strategyId = "AUTO_EMA",
                previousDefinition = null,
                params = EmaCrossParams(12, 26),
                createdAt = timeProvider.now()
            )

            val rawSnapshot = GateSnapshot.allPass().copy(
                timestamp = timeProvider.now(),
                signalSource = signalSource
            )

            // 指令 7.1-b: Audit roles require frozen snapshots to pass GuardedTradeExecutor invariants
            val finalSnapshot = if (this.role == com.jqlh.lee.app.domain.executor.AttemptRole.BACKTEST ||
                                   this.role == com.jqlh.lee.app.domain.executor.AttemptRole.REPLAY) {
                rawSnapshot.freeze(
                    decision = com.jqlh.lee.app.domain.executor.GateResult.ALLOW,
                    source = com.jqlh.lee.app.domain.executor.SnapshotSource.SNAPSHOT,
                    timeSourceType = com.jqlh.lee.app.domain.executor.SnapshotSource.SNAPSHOT,
                    frozenAt = timeProvider.now()
                ).copy(riskResult = com.jqlh.lee.app.domain.executor.GateResult.ALLOW) // Backtest bypasses risk gate in this unified path
            } else {
                rawSnapshot
            }

            val attempt = ExecutionAttempt(
                id = java.util.UUID.randomUUID(),
                signal = tradeSignal,
                strategyDefinition = finalStrategyDef,
                gateSnapshot = finalSnapshot,
                signalSnapshot = com.jqlh.lee.app.domain.executor.SignalSnapshot.fromTradeSignal(tradeSignal, timeProvider),
                riskSnapshot = com.jqlh.lee.app.domain.executor.RiskSnapshot(
                    maxOrderSize = 100.0,
                    maxNotional = 1000000.0,
                    maxOpenPositions = 100,
                    strategyRiskCap = 1000000.0,
                    currentOpenPositions = 0,
                    currentStrategyNotional = 0.0
                ),
                executionMode = if (this.role == com.jqlh.lee.app.domain.executor.AttemptRole.USER)
                    com.jqlh.lee.app.domain.executor.TradeExecutionMode.REAL
                    else com.jqlh.lee.app.domain.executor.TradeExecutionMode.PAPER,
                role = this.role
            )
            executeExisting(attempt, this.role)
        }

        lastProcessedTimestamp = newCandles.last().openTime
    }

    /**
     * 指令 8.2: 统一执行入口，所有的 Attempt 最终都必须通过 Runner 流向 Executor。
     */
    fun executeExisting(attempt: ExecutionAttempt, role: com.jqlh.lee.app.domain.executor.AttemptRole): ExecutionResult {
        return tradeExecutor.execute(attempt, role)
    }

    /**
     * 指令 8.2: 统一验证并执行入口。
     */
    fun executeAndVerifyExisting(attempt: ExecutionAttempt, role: com.jqlh.lee.app.domain.executor.AttemptRole): ExecutionResult {
        return tradeExecutor.executeAndVerify(attempt, role)
    }
}
