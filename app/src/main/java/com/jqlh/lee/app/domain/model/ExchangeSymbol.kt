package com.jqlh.lee.app.domain.model

/**
 * 交易所币种信息 (Phase 7.3-C)。
 */
data class ExchangeSymbol(
    val symbol: String,
    val spot: Boolean,
    val futures: Boolean
)
