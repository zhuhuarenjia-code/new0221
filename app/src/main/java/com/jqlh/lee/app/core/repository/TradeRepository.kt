package com.jqlh.lee.app.core.repository

import com.jqlh.lee.app.core.model.Trade

interface TradeRepository {
    fun appendTrade(trade: Trade)
    fun getAllTrades(): List<Trade>
    fun clear()
}
