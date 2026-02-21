package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyDefinition
import java.util.UUID

/**
 * 代表一个完整的交易执行尝试。
 * 它持有唯一的 [id]、目标 [signal]（及其快照 [signalSnapshot]）以及在尝试开始时冻结的 [gateSnapshot]。
 * 指令 4.1：关联 StrategyDefinition。
 */
data class ExecutionAttempt(
    val id: UUID,
    val signal: TradeSignal,
    val strategyDefinition: StrategyDefinition,
    val gateSnapshot: GateSnapshot,
    val signalSnapshot: SignalSnapshot,
    val riskSnapshot: RiskSnapshot = RiskSnapshot(
        maxOrderSize = Double.MAX_VALUE,
        maxNotional = Double.MAX_VALUE,
        maxOpenPositions = Int.MAX_VALUE,
        strategyRiskCap = Double.MAX_VALUE,
        currentOpenPositions = 0,
        currentStrategyNotional = 0.0,
        originalStatus = DecisionResult.Undecided
    ),
    val executionMode: TradeExecutionMode = TradeExecutionMode.REAL,
    val originalAttemptId: UUID? = null,
    val parentAttemptId: UUID? = null,
    val role: AttemptRole = AttemptRole.USER
)
