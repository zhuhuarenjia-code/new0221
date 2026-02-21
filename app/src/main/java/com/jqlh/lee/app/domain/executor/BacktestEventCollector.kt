package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.TradeSignal

/**
 * 一个专门用于回测和测试的 `TradeExecutor` 实现。
 */
class BacktestEventCollector : TradeExecutor {
    val signals = mutableListOf<TradeSignal>()

    override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        signals.add(attempt.signal)
        return ExecutionResult.Allowed("Backtest")
    }

    override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        return execute(attempt, role)
    }
}
