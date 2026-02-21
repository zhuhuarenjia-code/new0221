package com.jqlh.lee.app.core.model

import java.math.BigDecimal

data class Order(
    val orderId: String,
    val symbol: String,
    val side: OrderSide,
    val price: BigDecimal,
    val quantity: BigDecimal,
    val status: OrderStatus,
    val createTime: Long
)
