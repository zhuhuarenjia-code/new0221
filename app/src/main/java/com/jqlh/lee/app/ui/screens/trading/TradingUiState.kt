package com.jqlh.lee.app.ui.screens.trading

import androidx.compose.runtime.Immutable
import com.jqlh.lee.app.domain.model.*
import com.jqlh.lee.app.domain.executor.ApiVerificationState
import com.jqlh.lee.app.domain.executor.ExecutionRecord
import com.jqlh.lee.app.domain.executor.StatisticsSnapshot
import com.jqlh.lee.app.viewmodel.*
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

@Immutable
data class TradingUiState(
    val market: MarketUiState = MarketUiState(),
    val kline: KlineUiState = KlineUiState(),
    val strategy: StrategyUiState = StrategyUiState(),
    val executions: ImmutableList<ExecutionRecord> = persistentListOf(),
    val isContextReady: Boolean = false,
    val apiState: ApiVerificationState = ApiVerificationState.NOT_VERIFIED
)

@Immutable
data class MarketUiState(
    val selectedPair: String = "BTC/USDT",
    val tickerState: TickerState = TickerState("", 0.0, 2),
    val dailyPriceChange: DailyPriceChange? = null,
    val isSymbolSupported: Boolean = true,
    val isMockSource: Boolean = false,
    val allSymbols: ImmutableList<String> = persistentListOf(),
    val searchQuery: String = ""
)

@Immutable
data class CandleRender(
    val openTime: Long,
    val x: Float,
    val openY: Float,
    val highY: Float,
    val lowY: Float,
    val closeY: Float,
    val isBullish: Boolean,
    val isFinal: Boolean
)

@Immutable
data class PriceLabel(
    val price: String,
    val x: Float,
    val y: Float
)

@Immutable
data class TimeLabel(
    val time: String,
    val x: Float
)

@Immutable
data class MarkerRender(
    val x: Float,
    val y: Float,
    val label: String,
    val color: Long, // Use Long for color ARGB to be more stable
    val type: MarkerType
)

@Immutable
data class IndicatorPoint(
    val x: Float,
    val y: Float
)

@Immutable
data class IndicatorRender(
    val name: String,
    val points: ImmutableList<IndicatorPoint>,
    val color: Long
)

@Immutable
data class KlineUiSnapshot(
    val candles: ImmutableList<CandleRender> = persistentListOf(),
    val yAxisLabels: ImmutableList<PriceLabel> = persistentListOf(),
    val xAxisLabels: ImmutableList<TimeLabel> = persistentListOf(),
    val markers: ImmutableList<MarkerRender> = persistentListOf(),
    val indicators: ImmutableList<IndicatorRender> = persistentListOf(),
    val priceAnchorY: Float? = null,
    val timeAnchorX: Float? = null,
    val scrollOffset: Float = 0f,
    val zoomScale: Float = 1f,
    val chartMax: Double = 0.0,
    val chartMin: Double = 0.0,
    val finalRange: Double = 0.0,
    val chartHeight: Float = 0f
)

@Immutable
data class KlineUiState(
    val selectedTimeframe: String = "15m",
    val klineState: KlineState = KlineState.Loading,
    val selectedCandleInfo: SelectedCandleInfo? = null,
    val selectedCandleOpenTime: Long? = null,
    val indicators: Map<String, List<Double?>> = emptyMap(),
    val chartMarkers: List<PriceMarker> = emptyList(),
    val snapshot: KlineUiSnapshot = KlineUiSnapshot()
)

@Immutable
data class StrategyUiState(
    val selectedStrategyName: String = "",
    val availableBalance: String = "0.00",
    val tradeAmount: String = "",
    val isSpotMode: Boolean = true,
    val leverage: Int = 1,
    val maxLeverage: Int = 20,
    val activeStrategies: ImmutableList<StrategyInstance> = persistentListOf(),
    val statistics: StatisticsSnapshot = StatisticsSnapshot(),
    val executionUiState: ExecutionUiState = ExecutionUiState.Idle,
    val isIgnoringBatteryOptimizations: Boolean = true
)
