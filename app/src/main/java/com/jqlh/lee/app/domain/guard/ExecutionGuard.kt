package com.jqlh.lee.app.domain.guard

import com.jqlh.lee.app.domain.model.StrategySignal

/**
 * 执行守卫接口。
 *
 * 职责：
 * - 在一个交易信号 (`StrategySignal`) 被真正执行之前，提供一个最终的决策点。
 * - 它可以用于实现各种形式的风控、安全检查或业务规则。
 *
 * 设计约束：
 * - 这是一个纯粹的 domain 层接口，不依赖任何外部实现。
 * - 它的实现应该是无副作用的，并且对于相同的输入应产生相同的输出。
 */
interface ExecutionGuard {
    /**
     * 决定一个策略信号是否允许被执行。
     *
     * @param signal 策略生成的交易信号。
     * @return `true` 表示允许继续执行；`false` 表示必须被拦截。
     */
    fun canExecute(signal: StrategySignal): Boolean
}
