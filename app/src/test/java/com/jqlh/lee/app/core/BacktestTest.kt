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
    }

    @Test
    fun testBalanceSettlement() {
        val strategy = TrendStrategyV1(period = 20)
        val repository = InMemoryTradeRepository()
        val initialBalance = BigDecimal("10000.00")
        val engine = BacktestEngine(strategy, repository, initialBalance = initialBalance)

        val klines = mutableListOf<Kline>()
        var currentTime = 1000L

        // Price 100 for 20 klines to stabilize EMA
        for (i in 1..20) {
            klines.add(createKline(currentTime, "100.0"))
            currentTime += 60000
        }
        // Price 110 -> Cross above EMA
        klines.add(createKline(currentTime, "110.0"))
        currentTime += 60000

        // Open LONG at 120
        klines.add(createKline(currentTime, "120.0"))
        currentTime += 60000

        // Price 90 -> Cross below EMA
        klines.add(createKline(currentTime, "90.0"))
        currentTime += 60000

        // Close at 80
        klines.add(createKline(currentTime, "80.0"))

        engine.runBacktest(klines)
        val state = engine.getAccountState()

        println("Final Balance: ${state.balance}")
        // Initial 10000. Open at 120, close at 80.
        // Price change = -40. ROI approx -33%.
        // Balance should be around 6666.
        assertTrue("Balance should decrease significantly due to loss", state.balance < initialBalance)
        assertTrue("Balance should be roughly 6666", state.balance > BigDecimal("6000") && state.balance < BigDecimal("7000"))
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
