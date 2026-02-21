package com.jqlh.lee.app.core

import com.jqlh.lee.app.core.engine.BacktestEngine
import com.jqlh.lee.app.core.model.Kline
import com.jqlh.lee.app.core.repository.InMemoryTradeRepository
import com.jqlh.lee.app.core.strategy.TrendStrategyV1
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class BacktestTest {

    @Test
    fun testBacktestExecution() {
        val strategy = TrendStrategyV1(period = 20)
        val repository = InMemoryTradeRepository()
        val engine = BacktestEngine(strategy, repository)

        // Generate 40 klines.
        // First 20 klines: price = 100
        // Next 10 klines: price = 110 (Crosses above EMA)
        // Next 10 klines: price = 90 (Crosses below EMA)

        val klines = mutableListOf<Kline>()
        var currentTime = 1000L

        for (i in 1..20) {
            klines.add(createKline(currentTime, "100.0"))
            currentTime += 60000
        }
        for (i in 1..10) {
            klines.add(createKline(currentTime, "110.0"))
            currentTime += 60000
        }
        for (i in 1..10) {
            klines.add(createKline(currentTime, "90.0"))
            currentTime += 60000
        }

        val result = engine.runBacktest(klines)

        result.printStatistics()

        assertTrue("Should have at least one round-trip trade", result.totalTrades > 0)
        assertTrue("Trade log should be populated", result.trades.isNotEmpty())

        // Verify no Double or LocalDateTime in the code (check via grep)
    }

    private fun createKline(timestamp: Long, price: String): Kline {
        val p = BigDecimal(price)
        return Kline(
            timestamp = timestamp,
            open = p,
            high = p,
            low = p,
            close = p,
            volume = BigDecimal("1.0"),
            isClosed = true
        )
    }
}
