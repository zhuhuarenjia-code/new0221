package com.jqlh.lee.app.domain.model

/**
 * K线图状态。
 * 指令 Phase 7.4: 严格生命周期定义。
 */
sealed class KlineState {
    object Loading : KlineState()

    data class Data(
        val symbol: String,
        val timeframe: String,
        val candles: List<Candle>,
        val isLive: Boolean,    // true = 最后一根在动
        val anchor: com.jqlh.lee.app.domain.engine.CandleAnchor? = null // Phase 7.4-E
    ) : KlineState()

    data class Error(val reason: String) : KlineState()
}
