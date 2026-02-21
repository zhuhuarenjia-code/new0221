package com.jqlh.lee.app.core.model

import java.math.BigDecimal

data class Position(
    val symbol: String,
    val direction: Direction,
    val entryPrice: BigDecimal,
    val quantity: BigDecimal,
    val leverage: BigDecimal,
    val unrealizedPnL: BigDecimal,
    val realizedPnL: BigDecimal,
    val openTime: Long
)
