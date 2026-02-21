package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.BacktestEventCollector
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.strategy.TradingStrategy
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class BacktestEngineTest {

    /**
     * 一个用于测试的模拟策略。
     *
     * 行为：
     * - 只在第一次被调用 `onKlines` 时，返回一个明确的 HOLD 信号。
     * - 所有后续的调用都返回 null，表示“什么都没发生”。
     */
    class MockStrategy : TradingStrategy {
        private var hasFired = false

        override fun onKlines(candles: List<Candle>): StrategySignal? {
            if (!hasFired && candles.isNotEmpty()) {
                hasFired = true
                return StrategySignal.LONG
            }
            return null
        }
    }

    @Test
    fun `runBacktest should forward single signal to executor and be deterministic`() {
        // 1. 准备测试数据
        // 包含 3 根已收盘的 K 线 和 1 根未收盘的 K 线
        val testCandles = listOf(
            Candle(TimeUnit.MINUTES.toMillis(0), TimeUnit.MINUTES.toMillis(1), 100.0, 110.0, 90.0, 105.0, 1000.0, true),
            Candle(TimeUnit.MINUTES.toMillis(1), TimeUnit.MINUTES.toMillis(2), 105.0, 115.0, 95.0, 110.0, 1200.0, true),
            Candle(TimeUnit.MINUTES.toMillis(2), TimeUnit.MINUTES.toMillis(3), 110.0, 120.0, 100.0, 115.0, 1300.0, true),
            Candle(TimeUnit.MINUTES.toMillis(3), TimeUnit.MINUTES.toMillis(4), 115.0, 125.0, 105.0, 120.0, 1400.0, false) // 未收盘
        )

        // --- 验证“完整跑通” ---
        val collector = BacktestEventCollector()
        val engine = BacktestEngine(
            strategy = MockStrategy(),
            tradeExecutor = collector,
            symbol = "BTC-USDT",
            size = "1"
        )
        engine.run(testCandles)
        val signals = collector.signals

        // 断言：MockStrategy 只会触发一次信号
        assertEquals(1, signals.size)
        assertEquals(StrategySignal.LONG, signals[0].side)
        assertEquals("BTC-USDT", signals[0].symbol)


        // --- 验证“确定性” ---
        // 严格按照“每一次 run() 都必须使用全新的 Strategy 实例”的铁律
        val collector1 = BacktestEventCollector()
        val engine1 = BacktestEngine(
            strategy = MockStrategy(),
            tradeExecutor = collector1,
            symbol = "BTC-USDT",
            size = "1"
        )
        engine1.run(testCandles)
        val result1 = collector1.signals

        val collector2 = BacktestEventCollector()
        val engine2 = BacktestEngine(
            strategy = MockStrategy(),
            tradeExecutor = collector2,
            symbol = "BTC-USDT",
            size = "1"
        )
        engine2.run(testCandles)
        val result2 = collector2.signals

        // 断言：对于相同的输入，两次独立运行的结果必须完全相同
        assertEquals(result1, result2)
    }
}
