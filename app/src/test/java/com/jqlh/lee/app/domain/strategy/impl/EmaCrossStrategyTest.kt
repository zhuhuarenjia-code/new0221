package com.jqlh.lee.app.domain.strategy.impl

import com.jqlh.lee.app.domain.engine.BacktestEngine
import com.jqlh.lee.app.domain.executor.BacktestEventCollector
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.StrategySignal
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class EmaCrossStrategyTest {

    @Test
    fun `emaCrossStrategy should trigger long and short signals correctly`() {
        // 1. 精心构造一组 K 线数据，用于触发一次金叉和一次死叉
        // 趋势：下跌 -> 盘整 -> 上涨（金叉） -> 盘整 -> 下跌（死叉）
        val klines = listOf(
            // 初始下跌趋势
            kline(0, 100.0),
            kline(1, 98.0),
            kline(2, 96.0),
            kline(3, 94.0),
            kline(4, 92.0),
            // 盘整并准备上涨
            kline(5, 91.0),
            kline(6, 91.5),
            // 价格上涨，短期线快速反应，触发金叉
            kline(7, 95.0), // <-- 预期金叉 LONG 信号在此处触发
            kline(8, 97.0),
            kline(9, 99.0),
            // 顶部盘整
            kline(10, 100.0),
            kline(11, 99.5),
            // 价格下跌，短期线快速反应，触发死叉
            kline(12, 95.0), // <-- 预期死叉 SHORT 信号在此处触发
            kline(13, 93.0),
            kline(14, 91.0)
        )

        // 2. 初始化回测引擎和策略
        val strategy = EmaCrossStrategy(
            com.jqlh.lee.app.domain.model.EmaCrossParams(
                shortPeriod = 3,
                longPeriod = 6
            )
        )
        val collector = BacktestEventCollector()
        val engine = BacktestEngine(
            strategy = strategy,
            tradeExecutor = collector,
            symbol = "BTC-USDT",
            size = "1"
        )

        // 3. 运行回测
        engine.run(klines)
        val signals = collector.signals
        signals.forEachIndexed { index, tradeSignal ->
            println("Signal $index: ${tradeSignal.side} at ${tradeSignal.symbol}")
        }

        // 4. 严格断言结果
        // a. 确认信号数量正确
        // 信号 0: SHORT (0 -> -0.42 交叉)
        // 信号 1: LONG (金叉)
        // 信号 2: SHORT (死叉)
        assertEquals("预期应恰好有 3 个交易信号", 3, signals.size)

        // b. 确认信号顺序和类型正确
        assertEquals("第一个信号应为 SHORT (初始交叉)", StrategySignal.SHORT, signals[0].side)
        assertEquals("第二个信号应为 LONG (金叉)", StrategySignal.LONG, signals[1].side)
        assertEquals("第三个信号应为 SHORT (死叉)", StrategySignal.SHORT, signals[2].side)
        assertEquals("Symbol 必须正确注入", "BTC-USDT", signals[1].symbol)
    }

    /**
     * 用于快速创建 K 线测试数据的辅助函数
     */
    private fun kline(minute: Long, close: Double): Candle {
        val openTime = TimeUnit.MINUTES.toMillis(minute)
        return Candle(
            openTime = openTime,
            closeTime = openTime + 60000,
            open = close - 1,
            high = close + 1,
            low = close - 2,
            close = close,
            volume = 100.0,
            isFinal = true // 回测数据全部视为已收盘
        )
    }
}
