package com.jqlh.lee.app.core

import com.jqlh.lee.app.core.engine.SimulationEngine
import com.jqlh.lee.app.core.model.Kline
import com.jqlh.lee.app.core.strategy.TrendStrategyV1
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class SimulationEngineTest {

    @Test
    fun testSimulationExecution() = runTest {
        val strategy = TrendStrategyV1(period = 20)
        val engine = SimulationEngine(strategy)

        val klines = mutableListOf<Kline>()
        var currentTime = 1000L

        // Price 100 for 20 klines
        for (i in 1..20) {
            engine.onNewKline(createKline(currentTime, "100.0"))
            currentTime += 60000
        }
        // Price 110 -> Signal OPEN_LONG
        engine.onNewKline(createKline(currentTime, "110.0"))
        currentTime += 60000

        // Price 120 -> Execute OPEN_LONG at 120
        engine.onNewKline(createKline(currentTime, "120.0"))
        currentTime += 60000

        val account = engine.account.value
        assertEquals(1, account.openPositions.size)
        assertTrue(account.balance < BigDecimal("10000"))

        val equityHistory = engine.equityHistory.value
        assertTrue(equityHistory.isNotEmpty())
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
