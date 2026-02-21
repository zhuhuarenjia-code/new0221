package com.jqlh.lee.app.domain.strategy.impl

import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.strategy.TradingStrategy

/**
 * 一个具体的交易策略实现：双EMA（指数移动平均线）交叉策略。
 *
 * 策略语义：
 * - 使用 K 线的收盘价（close）来计算 EMA。
 * - 当短期 EMA 从下向上穿越长期 EMA（金叉）时，产生 LONG 信号。
 * - 当短期 EMA 从上向下穿越长期 EMA（死叉）时，产生 SHORT 信号。
 * - 只在交叉发生的那一根 K 线上返回信号，其余时间必须返回 null。
 *
 * @param params 策略的参数对象，包含短周期和长周期。
 */
class EmaCrossStrategy(
    private val params: EmaCrossParams
) : TradingStrategy {

    private var shortEma: Double? = null
    private var longEma: Double? = null
    private var previousDiff: Double? = null

    private val shortAlpha = 2.0 / (params.shortPeriod + 1)
    private val longAlpha = 2.0 / (params.longPeriod + 1)

    override fun onKlines(candles: List<Candle>): StrategySignal? {
        var firstSignal: StrategySignal? = null

        for (candle in candles) {
            // 1. 递归计算 EMA
            shortEma = calculateEma(candle.close, shortEma, shortAlpha)
            longEma = calculateEma(candle.close, longEma, longAlpha)

            // 2. 计算当前差值
            val currentDiff = shortEma!! - longEma!!

            // 3. 严格遵循“第一次计算出 EMA 时不允许产生信号”的规则
            if (previousDiff == null) {
                previousDiff = currentDiff
                continue // 跳过本次循环，不产生信号
            }

            // 4. 严格使用“差值符号变化”的逻辑来判断交叉
            val signal = when {
                // 金叉 (从负或0 -> 正)
                previousDiff!! <= 0 && currentDiff > 0 -> StrategySignal.LONG
                // 死叉 (从正或0 -> 负)
                previousDiff!! >= 0 && currentDiff < 0 -> StrategySignal.SHORT
                else -> null
            }

            // 5. 如果找到了信号，并且这是批次中的第一个信号，则记录下来
            if (signal != null && firstSignal == null) {
                firstSignal = signal
            }

            // 6. 无论是否找到信号，都必须更新状态以供下一根 K 线使用
            previousDiff = currentDiff
        }

        // 循环结束后，返回捕获到的第一个信号（或 null）
        return firstSignal
    }

    /**
     * EMA 计算公式
     * EMA_today = price_today * α + EMA_yesterday * (1 - α)
     */
    private fun calculateEma(price: Double, previousEma: Double?, alpha: Double): Double {
        // 严格遵循“第一根 K 线的 EMA = close”的规则
        return previousEma?.let { price * alpha + it * (1 - alpha) } ?: price
    }
}
