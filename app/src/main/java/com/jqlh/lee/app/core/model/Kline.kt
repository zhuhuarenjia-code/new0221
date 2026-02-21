package com.jqlh.lee.app.core.model

import java.math.BigDecimal

data class Kline(
    val timestamp: Long,
    val open: BigDecimal,
    val high: BigDecimal,
    val low: BigDecimal,
    val close: BigDecimal,
    val volume: BigDecimal,
    val isClosed: Boolean
)
