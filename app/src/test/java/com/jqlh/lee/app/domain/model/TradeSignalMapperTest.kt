package com.jqlh.lee.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TradeSignalMapperTest {

    @Test
    fun `test strategy signal to trade signal mapping`() {
        val symbol = "BTC-USDT"
        val size = "1"
        val leverage = 10
        val strategySignal = StrategySignal.LONG

        val tradeSignal = strategySignal.toTradeSignal(symbol, size, leverage)

        assertEquals(symbol, tradeSignal.symbol)
        assertEquals(strategySignal, tradeSignal.side)
        assertEquals(size, tradeSignal.size)
        assertEquals(leverage, tradeSignal.leverage)
    }

    @Test
    fun `test trade signal hash is stable`() {
        val signal1 = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)
        val signal2 = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)

        assertEquals(signal1.hash(), signal2.hash())
    }
}
