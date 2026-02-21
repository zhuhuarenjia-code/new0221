package com.jqlh.lee.app.domain.model

/**
 * 定义了一根 K 线的唯一标识符。
 *
 * 语义：
 * (instId, bar, timestamp) 的组合在系统中唯一确定一根 K 线。
 * 这个类主要用作 Map 的 Key，以实现 K 线数据的去重和高效更新。
 */
data class KlineKey(
    /**
     * 交易对，如 "BTC-USDT"
     */
    val instId: String,
    /**
     * K线周期，如 "1m", "4H"
     */
    val bar: String,
    /**
     * K线的起始时间戳（毫秒）
     */
    val timestamp: Long
)
