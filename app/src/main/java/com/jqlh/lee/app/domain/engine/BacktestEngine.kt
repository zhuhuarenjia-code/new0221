package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.TradeExecutor
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.strategy.TradingStrategy
import com.jqlh.lee.app.domain.util.DeterministicTimeProvider

/**
 * 回测执行引擎。
 *
 * 职责：
 * 1. 在一个纯粹、确定性的环境中，离线执行一个交易策略，以验证其逻辑。
 * 2. 严格按照时间顺序，一次一根K线地喂入历史数据。
 * 3. 将策略产生的事件转发给外部提供的 `TradeExecutor`。
 *
 * 设计约束：
 * - 这是一个纯 JVM 组件，不依赖任何 Android SDK。
 * - 执行过程是单线程、顺序的。
 * - 不使用协程、Flow 或 LiveData。
 * - 是一个无副作用的、确定性的组件：相同的策略 + 相同的K线数据 + 相同的 Executor = 永远相同的行为。
 */
class BacktestEngine(
    private val strategy: TradingStrategy,
    private val tradeExecutor: TradeExecutor,
    private val symbol: String,
    private val size: String,
    private val leverage: Int? = null
) {
    /**
     * 对一份给定的历史K线数据，执行一次完整的策略回测。
     *
     * @param candles 一份历史K线数据，必须按时间戳升序排列。可以包含未收盘的 K 线。
     */
    fun run(candles: List<Candle>) {
        // 1. 为本次回测创建全新的、独立的上下文。
        val klineSeries = KlineSeries()
        val strategyRunner = StrategyRunner(
            strategy = strategy,
            klineSeries = klineSeries,
            tradeExecutor = tradeExecutor,
            timeProvider = DeterministicTimeProvider(0L), // Will be updated per step
            symbol = symbol,
            size = size,
            leverage = leverage
        )

        // 2. 严格按照时间顺序遍历所有传入的 K 线。
        for (candle in candles) {
            // 3. 将当前 K 线喂入缓存容器。
            klineSeries.addOrUpdate(candle)

            // 4. 使用当前 K 线的时间戳作为“当前服务器时间”，尝试驱动策略执行。
            // 这是回测的核心：将 K 线的时间戳视为模拟的时钟。
            val serverTime = candle.openTime

            // 指令 S7-03: 更新回测中的确定性时钟
            (strategyRunner.timeProvider as? DeterministicTimeProvider)?.setTime(serverTime)

            strategyRunner.run(serverTime)
        }
    }
}
