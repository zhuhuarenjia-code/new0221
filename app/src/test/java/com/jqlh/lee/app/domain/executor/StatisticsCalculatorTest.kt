package com.jqlh.lee.app.domain.executor

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class StatisticsCalculatorTest {

    private fun createRecord(
        symbol: String,
        type: String,
        price: Double,
        quantity: Double,
        time: Long
    ): ExecutionRecord {
        return ExecutionRecord(
            attemptId = UUID.randomUUID(),
            id = UUID.randomUUID().toString(),
            symbol = symbol,
            createdAt = time,
            time = time,
            signalHash = "hash",
            signalType = type,
            signalVersion = 1,
            gateSummary = "summary",
            executionMode = TradeExecutionMode.PAPER,
            role = AttemptRole.USER,
            status = ExecutionStatus.EXECUTED,
            price = price,
            quantity = quantity
        )
    }

    @Test
    fun `test basic trade statistics`() {
        val records = listOf(
            createRecord("BTC/USDT", "LONG", 50000.0, 0.1, 1000L),
            createRecord("BTC/USDT", "CLOSE", 51000.0, 0.1, 2000L)
        )

        val stats = StatisticsCalculator.calculate(records, 10000.0)

        assertEquals(1, stats.totalTrades)
        assertEquals(1.0, stats.winRate, 0.001)
        assertEquals(100.0, stats.totalPnL, 0.001)
        assertEquals(10100.0, stats.endingEquity, 0.001)
        assertEquals(0.0, stats.maxDrawdown, 0.001)
        assertEquals(Double.POSITIVE_INFINITY, stats.profitFactor ?: 0.0, 0.001)
    }

    @Test
    fun `test consecutive wins and losses`() {
        val records = listOf(
            createRecord("BTC/USDT", "LONG", 100.0, 1.0, 1000L),
            createRecord("BTC/USDT", "CLOSE", 110.0, 1.0, 2000L), // Win 1 (+10)

            createRecord("BTC/USDT", "LONG", 100.0, 1.0, 3000L),
            createRecord("BTC/USDT", "CLOSE", 115.0, 1.0, 4000L), // Win 2 (+15)

            createRecord("BTC/USDT", "SHORT", 100.0, 1.0, 5000L),
            createRecord("BTC/USDT", "CLOSE", 105.0, 1.0, 6000L), // Loss 1 (-5)

            createRecord("BTC/USDT", "SHORT", 100.0, 1.0, 7000L),
            createRecord("BTC/USDT", "CLOSE", 110.0, 1.0, 8000L)  // Loss 2 (-10)
        )

        val stats = StatisticsCalculator.calculate(records, 1000.0)

        assertEquals(4, stats.totalTrades)
        assertEquals(0.5, stats.winRate, 0.001)
        assertEquals(10.0, stats.totalPnL, 0.001)
        assertEquals(2, stats.maxConsecutiveWins)
        assertEquals(2, stats.maxConsecutiveLosses)
        assertEquals(25.0 / 15.0, stats.profitFactor!!, 0.001)
    }

    @Test
    fun `test drawdown calculation`() {
        val records = listOf(
            createRecord("BTC/USDT", "LONG", 100.0, 1.0, 1000L),
            createRecord("BTC/USDT", "CLOSE", 120.0, 1.0, 2000L), // Equity 1000 -> 1020

            createRecord("BTC/USDT", "LONG", 100.0, 1.0, 3000L),
            createRecord("BTC/USDT", "CLOSE", 80.0, 1.0, 4000L)   // Equity 1020 -> 1000 (DD = 20/1020 = 1.96%)
        )

        val stats = StatisticsCalculator.calculate(records, 1000.0)
        assertEquals(0.0196, stats.maxDrawdown, 0.0001)
    }
}
