package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.TradeSignal

/**
 * 一个“无操作”的交易执行器实现。
 * 指令 4.3.3：提供 NoOpTradeExecutor。
 */
class NoOpTradeExecutor : TradeExecutor {
    override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        return ExecutionResult.Allowed("Noop")
    }

    override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        return execute(attempt, role)
    }
}
