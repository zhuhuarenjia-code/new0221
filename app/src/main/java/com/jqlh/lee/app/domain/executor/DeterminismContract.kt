package com.jqlh.lee.app.domain.executor

/**
 * 决定论合同。
 * 定义策略是否满足确定性重放的要求。
 */
interface DeterminismContract {
    /**
     * 检查给定的策略和版本是否是确定性的。
     */
    fun isDeterministic(strategyId: String, version: Int): Boolean
}

/**
 * 默认决定论合同实现。
 */
class DefaultDeterminismContract : DeterminismContract {
    override fun isDeterministic(strategyId: String, version: Int): Boolean {
        // 默认实现可以查表或通过 StrategyDefinition 属性判断
        return false
    }
}
