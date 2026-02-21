package com.jqlh.lee.app.domain.executor

/**
 * 交易执行器的统一接口，定义了“交易执行层”的抽象边界。
 */
interface TradeExecutor {

    /**
     * 执行一个交易信号。
     * @param attempt 当前执行尝试的上下文（包含信号、ID和安全快照）
     * @param role 尝试角色（USER/REPLAY等）
     * @return 执行结果 ExecutionResult
     */
    fun execute(attempt: ExecutionAttempt, role: AttemptRole = AttemptRole.USER): ExecutionResult

    /**
     * 执行交易信号并验证。
     * @param attempt 当前执行尝试的上下文（包含信号、ID和安全快照）
     * @param role 尝试角色（USER/REPLAY等）
     * @return 执行结果 ExecutionResult
     */
    fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole = AttemptRole.USER): ExecutionResult
}
