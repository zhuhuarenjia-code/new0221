package com.jqlh.lee.app.domain.model

/**
 * EmaCrossStrategy 的参数对象。
 *
 * 使用一个不可变的数据类来封装所有策略参数，有以下好处：
 * 1. **清晰性**：将相关的参数组合在一起，使构造函数更简洁。
 * 2. **安全性**：不可变性确保了参数在策略的生命周期内不会被意外修改。
 * 3. **扩展性**：如果未来需要增加新的参数（例如，止损、止盈），只需修改这个数据类，而不需要改变策略的构造函数签名。
 *
 * @property shortPeriod 短周期 EMA 的计算周期。
 * @property longPeriod 长周期 EMA 的计算周期。
 */
import com.jqlh.lee.app.domain.strategy.StrategyParams

data class EmaCrossParams(
    val shortPeriod: Int,
    val longPeriod: Int
) : StrategyParams {
    override fun toCanonicalMap(): Map<String, Any> {
        return mapOf(
            "longPeriod" to longPeriod,
            "shortPeriod" to shortPeriod
        ).toSortedMap()
    }
}
