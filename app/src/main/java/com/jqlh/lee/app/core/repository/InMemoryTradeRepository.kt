package com.jqlh.lee.app.core.repository

import com.jqlh.lee.app.core.model.Trade

class InMemoryTradeRepository : TradeRepository {
    private val trades = mutableListOf<Trade>()

    override fun appendTrade(trade: Trade) {
        trades.add(trade)
    }

    override fun getAllTrades(): List<Trade> {
        return trades.toList()
    }

    override fun clear() {
        trades.clear()
    }
}
