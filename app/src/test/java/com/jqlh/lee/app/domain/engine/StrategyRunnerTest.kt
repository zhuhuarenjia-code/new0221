package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.ExecutionAttempt
import com.jqlh.lee.app.domain.executor.AttemptRole
import com.jqlh.lee.app.domain.executor.ExecutionResult
import com.jqlh.lee.app.domain.executor.TradeExecutor
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.TradingStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class StrategyRunnerTest {

    // A mock TradingStrategy that always returns a specific signal.
    private class MockStrategy(private val signalToReturn: StrategySignal?) : TradingStrategy {
        override fun onKlines(candles: List<Candle>): StrategySignal? {
            return signalToReturn
        }
    }

    // A mock TradeExecutor that records the signal it receives.
    private class MockTradeExecutor : TradeExecutor {
        var executedTradeSignal: TradeSignal? = null
        override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
            executedTradeSignal = attempt.signal
            return ExecutionResult.Allowed("Mocked")
        }

        override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
            return execute(attempt, role)
        }
    }

    @Test
    fun `run should call tradeExecutor when strategy produces a signal`() {
        // 1. Arrange
        val klineTimestamp = TimeUnit.MINUTES.toMillis(1)
        val testCandle = Candle(
            openTime = klineTimestamp,
            closeTime = klineTimestamp + 60000,
            open = 100.0, high = 110.0, low = 90.0, close = 105.0,
            volume = 1000.0,
            isFinal = true
        )
        val expectedSignal = StrategySignal.LONG

        val klineSeries = KlineSeries()
        klineSeries.addOrUpdate(testCandle)

        val mockStrategy = MockStrategy(expectedSignal)
        val mockExecutor = MockTradeExecutor()

        val strategyRunner = StrategyRunner(
            strategy = mockStrategy,
            klineSeries = klineSeries,
            tradeExecutor = mockExecutor,
            symbol = "BTC-USDT",
            size = "1"
        )

        // 2. Act
        strategyRunner.run(serverTime = klineTimestamp)

        // 3. Assert
        assertTrue("TradeExecutor's execute method should have been called", mockExecutor.executedTradeSignal != null)
        assertEquals("Symbol mismatch", "BTC-USDT", mockExecutor.executedTradeSignal?.symbol)
        assertEquals("Signal side mismatch", expectedSignal, mockExecutor.executedTradeSignal?.side)
        assertEquals("Size mismatch", "1", mockExecutor.executedTradeSignal?.size)
    }
}
