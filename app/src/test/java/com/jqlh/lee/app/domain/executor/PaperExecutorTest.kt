package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.PositionSide
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class PaperExecutorTest {

    private fun createAttempt(signal: TradeSignal): ExecutionAttempt {
        val strategyDef = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26))
        return ExecutionAttempt(UUID.randomUUID(), signal, strategyDef, GateSnapshot.allPass(), SignalSnapshot.fromTradeSignal(signal))
    }

    @Test
    fun `execute LONG should open position when none exists`() {
        val executor = PaperExecutor()
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1.0", 10)
        val attempt = createAttempt(signal)

        executor.execute(attempt)

        val pos = executor.getCurrentPosition()
        assertNotNull(pos)
        assertEquals(PositionSide.LONG, pos?.side)
        assertEquals(1.0, pos?.quantity ?: 0.0, 0.0001)
    }

    @Test
    fun `execute SHORT should open position when none exists`() {
        val executor = PaperExecutor()
        val signal = TradeSignal("BTC-USDT", StrategySignal.SHORT, "0.5", 10)
        val attempt = createAttempt(signal)

        executor.execute(attempt)

        val pos = executor.getCurrentPosition()
        assertNotNull(pos)
        assertEquals(PositionSide.SHORT, pos?.side)
        assertEquals(1.0, pos?.quantity ?: 0.0, 0.0001)
    }

    @Test
    fun `execute CLOSE should clear existing position`() {
        val executor = PaperExecutor()

        // Open it first
        val openSignal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1.0", 10)
        executor.execute(createAttempt(openSignal))
        assertNotNull(executor.getCurrentPosition())

        // Close it
        val closeSignal = TradeSignal("BTC-USDT", StrategySignal.CLOSE, "0", null)
        executor.execute(createAttempt(closeSignal))
        assertNull(executor.getCurrentPosition())
    }

    @Test
    fun `execute LONG when position already exists should do nothing`() {
        val executor = PaperExecutor()

        val openSignal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1.0", 10)
        executor.execute(createAttempt(openSignal))
        val firstPos = executor.getCurrentPosition()

        val secondSignal = TradeSignal("BTC-USDT", StrategySignal.LONG, "2.0", 10)
        executor.execute(createAttempt(secondSignal))
        val secondPos = executor.getCurrentPosition()

        assertEquals(firstPos, secondPos)
    }

    @Test
    fun `execute SHORT when position already exists should do nothing`() {
        val executor = PaperExecutor()

        val openSignal = TradeSignal("BTC-USDT", StrategySignal.SHORT, "1.0", 10)
        executor.execute(createAttempt(openSignal))
        val firstPos = executor.getCurrentPosition()

        val secondSignal = TradeSignal("BTC-USDT", StrategySignal.SHORT, "2.0", 10)
        executor.execute(createAttempt(secondSignal))
        val secondPos = executor.getCurrentPosition()

        assertEquals(firstPos, secondPos)
    }

    @Test
    fun `execute CLOSE when no position exists should do nothing`() {
        val executor = PaperExecutor()
        assertNull(executor.getCurrentPosition())

        val closeSignal = TradeSignal("BTC-USDT", StrategySignal.CLOSE, "0", null)
        executor.execute(createAttempt(closeSignal))
        assertNull(executor.getCurrentPosition())
    }

    @Test
    fun `execute HOLD should do nothing`() {
        val executor = PaperExecutor()
        assertNull(executor.getCurrentPosition())

        val holdSignal = TradeSignal("BTC-USDT", StrategySignal.HOLD, "0", null)
        executor.execute(createAttempt(holdSignal))
        assertNull(executor.getCurrentPosition())
    }
}
