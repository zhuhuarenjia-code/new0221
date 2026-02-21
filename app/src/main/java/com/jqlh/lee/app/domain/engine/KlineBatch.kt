package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.model.Candle

/**
 * 行情数据源类型。
 */
enum class MarketDataSource {
    OKX_MOCK,
    OKX_WS,
    OKX_REST
}

/**
 * K 线 Anchor 注入 (Phase 7.4-E)。
 */
data class CandleAnchor(
    val currentPrice: Double,
    val priceY: Float,
    val nowMs: Long,
    val xRatio: Float // (now - openTime) / timeframe
)

/**
 * K 线批量更新包（行情流输入单位）。
 *
 * 规则：
 * 1. Snapshot：用于初始化。
 * 2. Incremental：只允许追加新 candle 或更新最后一根未 final 的 candle。
 */
data class KlineBatch(
    val symbol: String,
    val timeframe: String,
    val candles: List<Candle>,
    val source: MarketDataSource,
    val isSnapshot: Boolean, // true=初始化全量，false=增量
    val anchor: CandleAnchor? = null // Phase 7.4-E
)
