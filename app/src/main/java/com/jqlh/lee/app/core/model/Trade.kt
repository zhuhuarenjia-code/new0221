package com.jqlh.lee.app.core.model

import java.math.BigDecimal

data class Trade(
    val tradeId: String,
    val symbol: String,
    val side: OrderSide,
    val price: BigDecimal,
    val quantity: BigDecimal,
    val timestamp: Long,
    val fee: BigDecimal = BigDecimal.ZERO
)
