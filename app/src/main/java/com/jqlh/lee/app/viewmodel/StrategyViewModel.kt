package com.jqlh.lee.app.viewmodel

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jqlh.lee.app.auth.InMemoryApiCredentialProvider
import com.jqlh.lee.app.domain.auth.ApiCredentialProvider
import com.jqlh.lee.app.domain.auth.GuardedApiCredentialProvider
import com.jqlh.lee.app.domain.engine.*
import com.jqlh.lee.app.domain.executor.*
import com.jqlh.lee.app.domain.executor.UserFacingReasonMapper
import com.jqlh.lee.app.domain.util.DeterministicTimeProvider
import com.jqlh.lee.app.domain.util.SystemTimeProvider
import com.jqlh.lee.app.domain.util.TimeProvider
import com.jqlh.lee.app.domain.guard.SimpleExecutionGuard
import com.jqlh.lee.app.domain.license.LocalLicenseManager
import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.model.*
import com.jqlh.lee.app.domain.strategy.StrategyDefinition
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import com.jqlh.lee.app.core.engine.SimulationEngine
import com.jqlh.lee.app.core.model.EquityPoint
import com.jqlh.lee.app.core.model.Kline
import com.jqlh.lee.app.core.strategy.TrendStrategyV1
import com.jqlh.lee.app.runtime.EngineRuntimeController
import java.math.BigDecimal
import com.jqlh.lee.app.util.SystemUtils
import com.jqlh.lee.app.ui.screens.trading.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.collections.immutable.*
import java.util.UUID
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import kotlin.random.Random

/**
 * 价格标记类型。
 * Phase 7.5-Markers: 补全开平仓语义。
 */
enum class MarkerType {
    LONG_ENTRY,
    LONG_CLOSE,
    SHORT_ENTRY,
    SHORT_CLOSE,
    BLOCKED
}

/**
 * 价格标记。
 */
data class PriceMarker(
    val timestamp: Long,
    val type: MarkerType,
    val label: String,
    val price: String
)


/**
 * 选中 K 线信息模型 (Phase 7.5-A)。
 * 包含 OHLC 及 涨跌语义。
 */
data class SelectedCandleInfo(
    val openTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val delta: Double,
    val percent: Double,
    val amplitude: Double
)

/**
 * 当日涨跌源 (Phase 7.5)。
 */
enum class DailyChangeSource {
    DAILY_KLINE,
    FALLBACK_24H
}

/**
 * 当日涨跌模型 (Phase 7.5)。
 */
data class DailyPriceChange(
    val dayOpen: Double,
    val delta: Double,
    val percent: Double,
    val source: DailyChangeSource
)

/**
 * 实时行情状态（原子组合）。
 * 指令 Phase 7.4: 强制标准定义。
 */
data class TickerState(
    val symbol: String,
    val price: Double,
    val precision: Int,
    val change24h: Double = 0.0, // 记录 Ticker 原始 24h 涨跌幅
    val open24h: Double = 0.0     // 记录 00:00 UTC 开盘价 (Phase 7.5)
)

/**
 * 交易意图。
 * 指令 7.3-D: 显式 Intent 白名单。
 */
sealed class TradingIntent {
    data class RunStrategy(val side: com.jqlh.lee.app.domain.model.StrategySignal) : TradingIntent()
    data class StopStrategy(val attemptId: UUID, val closePositions: Boolean) : TradingIntent()
    data class SwitchMode(val mode: TradeExecutionMode) : TradingIntent()
    data class SelectStrategy(val name: String) : TradingIntent()
    data class SelectPair(val pair: String) : TradingIntent()
    data class SearchPair(val query: String) : TradingIntent()
    data class UpdateAmount(val amount: String) : TradingIntent()
    data class UpdateLeverage(val leverage: Int) : TradingIntent()
    data class ToggleSpotMode(val isSpot: Boolean) : TradingIntent()
    data class Navigate(val target: NavigationTarget) : TradingIntent()
    data class SelectTimeframe(val timeframe: String) : TradingIntent()
    data class SelectCandle(val openTime: Long?) : TradingIntent()
    object SaveCredentials : TradingIntent()
    object ConfirmTrade : TradingIntent()
    object CancelTrade : TradingIntent()
    object RequestIgnoreBatteryOptimizations : TradingIntent()
}

/**
 * 市场数据订阅状态。
 */
enum class MarketDataState {
    CONNECTING,
    READY
}

/**
 * 策略上下文状态。
 */
enum class StrategyContextState {
    RESETTING,
    INITIALIZED
}

/**
 * 策略主视图模型。
 * 指令 5.2.5：支持 Attempt 生命周期模型。
 * 指令 7.3-D: UI ↔ Domain 完整对接。
 */
class StrategyViewModel(
    private val inMemoryProvider: InMemoryApiCredentialProvider = InMemoryApiCredentialProvider(),
    private val apiVerificationRepository: ApiVerificationStateRepository = DefaultApiVerificationStateRepository(),
    private val exchangeSymbolRepository: ExchangeSymbolRepository = DefaultExchangeSymbolRepository(),
    private val confirmationStore: HumanConfirmationStore = DefaultHumanConfirmationStore(),
    private val safetyGate: FinalTradeSafetyGate = DefaultTradeSafetyGate(),
    private val historyRepository: ExecutionHistoryRepository,
    private val journalRepository: ExecutionJournalRepository,
    private val userSettingsRepository: com.jqlh.lee.app.data.settings.UserSettingsRepository? = null,
    private val timeProvider: TimeProvider = SystemTimeProvider(),
    private val marketDataService: MarketDataService = MarketDataService(),
    private val initialState: EngineRuntimeState? = null
) : ViewModel() {

    private val TAG = "StrategyViewModel"

    private val _apiKey = MutableStateFlow("")
    val apiKey = _apiKey.asStateFlow()

    private val _secretKey = MutableStateFlow("")
    val secretKey = _secretKey.asStateFlow()

    private val _passphrase = MutableStateFlow("")
    val passphrase = _passphrase.asStateFlow()

    private val _shortPeriod = MutableStateFlow("12")
    val shortPeriod = _shortPeriod.asStateFlow()

    private val _longPeriod = MutableStateFlow("26")
    val longPeriod = _longPeriod.asStateFlow()

    private val _executionUiState = MutableStateFlow<ExecutionUiState>(ExecutionUiState.Idle)
    val executionUiState = _executionUiState.asStateFlow()

    private val _executionMode = MutableStateFlow(TradeExecutionMode.PAPER)
    val executionMode = _executionMode.asStateFlow()

    private val _navigationTarget = MutableStateFlow(NavigationTarget.REAL)
    val navigationTarget = _navigationTarget.asStateFlow()

    // UI state for trading parameters
    private val _selectedStrategyName = MutableStateFlow("EMA_CROSS_BTC")
    val selectedStrategyName = _selectedStrategyName.asStateFlow()

    private val _selectedPair = MutableStateFlow("ETH/USDT")
    val selectedPair = _selectedPair.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow("15m")
    val selectedTimeframe = _selectedTimeframe.asStateFlow()

    private val _isSpotMode = MutableStateFlow(false)
    val isSpotMode = _isSpotMode.asStateFlow()

    private val _leverage = MutableStateFlow(5)
    val leverage = _leverage.asStateFlow()

    private val _maxLeverage = MutableStateFlow(100)
    val maxLeverage = _maxLeverage.asStateFlow()

    private val _tradeAmount = MutableStateFlow("")
    val tradeAmount = _tradeAmount.asStateFlow()

    private val _isIgnoringBatteryOptimizations = MutableStateFlow(true)
    val isIgnoringBatteryOptimizations = _isIgnoringBatteryOptimizations.asStateFlow()

    fun checkBatteryOptimizations(context: Context) {
        _isIgnoringBatteryOptimizations.value = SystemUtils.isIgnoringBatteryOptimizations(context)
        if (!_isIgnoringBatteryOptimizations.value) {
            Log.w(TAG, "[SYSTEM] Battery optimization is ENABLED. Engine survival at risk.")
        }
    }

    // Domain data flows
    private val _accountSnapshot = MutableStateFlow(
        initialState?.let {
            AccountSnapshot(
                availableBalance = String.format(Locale.US, "%.2f", it.accountEquity),
                totalEquity = String.format(Locale.US, "%.2f", it.accountEquity),
                timestamp = timeProvider.now()
            )
        } ?: AccountSnapshot("10,000.00", "10,000.00", timestamp = SystemTimeProvider().now())
    )
    val accountSnapshot = _accountSnapshot.asStateFlow()

    val availableBalance = _accountSnapshot.map { it.availableBalance }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), "0.00")

    // Symbol Registry with Metadata (Instruction 7.3-C.2)
    data class SymbolMetadata(val name: String, val pricePrecision: Int)
    private val symbolRegistry = listOf(
        SymbolMetadata("BTC/USDT", 2),
        SymbolMetadata("ETH/USDT", 2),
        SymbolMetadata("DOGE/USDT", 5),
        SymbolMetadata("SOL/USDT", 2),
        SymbolMetadata("BNB/USDT", 2),
        SymbolMetadata("XRP/USDT", 4),
        SymbolMetadata("ADA/USDT", 4),
        SymbolMetadata("DOT/USDT", 4),
        SymbolMetadata("MATIC/USDT", 4),
        SymbolMetadata("LTC/USDT", 2),
        SymbolMetadata("SHIB/USDT", 8),
        SymbolMetadata("AVAX/USDT", 2),
        SymbolMetadata("LINK/USDT", 3),
        SymbolMetadata("UNI/USDT", 3),
        SymbolMetadata("FET/USDT", 4),
        SymbolMetadata("ICP/USDT", 2),
        SymbolMetadata("NEAR/USDT", 3),
        SymbolMetadata("APT/USDT", 2),
        SymbolMetadata("OP/USDT", 3),
        SymbolMetadata("ARB/USDT", 4),
        SymbolMetadata("STX/USDT", 4),
        SymbolMetadata("PEPE/USDT", 8),
        SymbolMetadata("ORDI/USDT", 3),
        SymbolMetadata("SATS/USDT", 8),
        SymbolMetadata("TIA/USDT", 4),
        SymbolMetadata("INJ/USDT", 3),
        SymbolMetadata("FIL/USDT", 3),
        SymbolMetadata("ATOM/USDT", 3),
        SymbolMetadata("ETC/USDT", 3),
        SymbolMetadata("BCH/USDT", 2)
    )

    private val _symbolSearchQuery = MutableStateFlow("")
    val symbolSearchQuery = _symbolSearchQuery.asStateFlow()

    // Phase 7.3: 搜索流程修正
    // 搜索源必须为 ViewModel 内 symbolRegistry（UI 支持列表）
    val filteredSymbols = _symbolSearchQuery.map { query ->
        val uiList = symbolRegistry.map { it.name }
        if (query.isEmpty()) {
            uiList
        } else {
            // 搜索流程：UI_SYMBOL_LIST → filter(query)
            uiList.filter { it.contains(query, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 维持兼容性
    val allSymbols = filteredSymbols

    // Reactive Market Data (Instruction 7.4-01)
    private val _tickerState = MutableStateFlow(TickerState("", 0.0, 2))
    val tickerState = _tickerState.asStateFlow()

    // Phase 7.5-Replay: 时间主权与回放时钟 (Default to MAX for Live mode)
    private val _virtualTime = MutableStateFlow(Long.MAX_VALUE)
    val virtualTime = _virtualTime.asStateFlow()

    // --- Kline & Selection State (Must be defined first for derived flows) ---
    private val _klines = MutableStateFlow<KlineState>(KlineState.Loading)
    val klines = _klines.asStateFlow()

    private val _simulationEquity = MutableStateFlow<List<EquityPoint>>(emptyList())
    val simulationEquity = _simulationEquity.asStateFlow()

    private var simulationEngine: SimulationEngine? = null
    private var simulationJob: Job? = null

    fun startSimulation() {
        if (simulationEngine == null) {
            simulationEngine = SimulationEngine(TrendStrategyV1(20))
        }
        simulationEngine?.reset()

        simulationJob = viewModelScope.launch {
            simulationEngine?.equityHistory?.collect {
                _simulationEquity.value = it
            }
        }
        Log.i(TAG, "[SIMULATION] Started")
    }

    fun stopSimulation() {
        simulationJob?.cancel()
        simulationEngine?.reset()
        Log.i(TAG, "[SIMULATION] Stopped")
    }

    fun observeEquity(): StateFlow<List<EquityPoint>> = simulationEquity

    private fun Candle.toKline(): Kline = Kline(
        timestamp = openTime,
        open = BigDecimal.valueOf(open),
        high = BigDecimal.valueOf(high),
        low = BigDecimal.valueOf(low),
        close = BigDecimal.valueOf(close),
        volume = BigDecimal.valueOf(volume),
        isClosed = isFinal
    )

    private val _selectedCandleOpenTime = MutableStateFlow<Long?>(null)
    val selectedCandleOpenTime = _selectedCandleOpenTime.asStateFlow()

    /**
     * 当日涨跌派生流 (Phase 7.5)。
     * 实时价格涨跌语义对齐交易所（当日 00:00 UTC 至今）。
     */
    val dailyPriceChange: StateFlow<DailyPriceChange?> = combine(
        _tickerState,
        _klines
    ) { ticker, kline ->
        if (ticker.price == 0.0) return@combine null

        // 尝试从 1D Kline 获取
        if (kline is KlineState.Data && kline.timeframe == "1d") {
            val todayCandle = kline.candles.lastOrNull()
            if (todayCandle != null) {
                val delta = ticker.price - todayCandle.open
                return@combine DailyPriceChange(
                    dayOpen = todayCandle.open,
                    delta = delta,
                    percent = delta / todayCandle.open * 100.0,
                    source = DailyChangeSource.DAILY_KLINE
                )
            }
        }

        // Fallback to Ticker 24h (which is already 00:00 UTC based in our mock)
        val dayOpen = if (ticker.open24h > 0) ticker.open24h else ticker.price / (1 + ticker.change24h / 100.0)
        val delta = ticker.price - dayOpen
        DailyPriceChange(
            dayOpen = dayOpen,
            delta = delta,
            percent = ticker.change24h,
            source = DailyChangeSource.FALLBACK_24H
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * 选中 K 线详情 (Phase 7.5-A)。
     * 仅服务选中浮层，与 Ticker 24h 语义完全解耦。
     */
    val selectedCandleInfo: StateFlow<SelectedCandleInfo?> = combine(
        _selectedCandleOpenTime,
        _klines
    ) { selectedTime, kline ->
        if (selectedTime != null && kline is KlineState.Data) {
            kline.candles.find { it.openTime == selectedTime }?.let { c ->
                SelectedCandleInfo(
                    openTime = c.openTime,
                    open = c.open,
                    high = c.high,
                    low = c.low,
                    close = c.close,
                    delta = c.close - c.open,
                    percent = (c.close - c.open) / c.open * 100.0,
                    amplitude = (c.high - c.low) / c.open * 100.0
                )
            }
        } else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * 技术指标 (Phase 7.4)。
     * 强制语义：禁止使用 FORMING bar。
     */
    val indicators = _klines.map { state ->
        if (state is KlineState.Data) {
            val closedCandles = state.candles.filter { it.isFinal }
            if (closedCandles.size >= 7) {
                val ma7 = calculateMA(closedCandles, 7)
                mapOf("MA7" to ma7)
            } else emptyMap()
        } else emptyMap()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private fun calculateMA(candles: List<Candle>, period: Int): List<Double?> {
        val result = mutableListOf<Double?>()
        for (i in candles.indices) {
            if (i < period - 1) {
                result.add(null)
            } else {
                val sum = candles.subList(i - period + 1, i + 1).sumOf { it.close }
                result.add(sum / period)
            }
        }
        return result
    }

    private val _marketDataState = MutableStateFlow(MarketDataState.READY)
    val marketDataState = _marketDataState.asStateFlow()

    private val _strategyContextState = MutableStateFlow(StrategyContextState.INITIALIZED)
    val strategyContextState = _strategyContextState.asStateFlow()

    private val _symbolSupportState = MutableStateFlow(SymbolSupportState.SUPPORTED)
    val symbolSupportState = _symbolSupportState.asStateFlow()

    // 兼容性字段，用于 UI 快速判断
    val isSymbolSupported = _symbolSupportState.map { it == SymbolSupportState.SUPPORTED }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)

    private val _isMockSource = MutableStateFlow(false)
    val isMockSource = _isMockSource.asStateFlow()

    // API Verification Status (Instruction 7.3-3)
    private val _apiState = MutableStateFlow(ApiVerificationState.NOT_VERIFIED)
    val apiState = _apiState.asStateFlow()

    // Active Strategy Instances (Instruction 7.3-C)
    private val _activeStrategies = MutableStateFlow<List<StrategyInstance>>(
        initialState?.openPosition?.let { pos ->
            listOf(
                StrategyInstance(
                    attemptId = pos.rootAttemptId ?: UUID.randomUUID(),
                    symbol = pos.symbol,
                    side = if (pos.side == "LONG") com.jqlh.lee.app.domain.model.StrategySignal.LONG else com.jqlh.lee.app.domain.model.StrategySignal.SHORT,
                    mode = TradeExecutionMode.PAPER, // Default to PAPER for recovered state in this phase
                    leverage = 1,
                    size = pos.quantity.toString(),
                    createdAt = pos.entryTime
                )
            )
        } ?: emptyList()
    )
    val activeStrategies = _activeStrategies.asStateFlow()

    // Viewport state for K-line (Phase 7.6)
    private val _scrollOffset = MutableStateFlow(0f)
    private val _zoomScale = MutableStateFlow(1f)
    private val _canvasWidth = MutableStateFlow(0f)
    private val _canvasHeight = MutableStateFlow(0f)

    private fun getDrawableWidth(width: Float): Float {
        if (width <= 0f) return 0f
        val density = (width / 360f).coerceAtLeast(1f)
        val priceAxisWidthPx = 50f * density
        return width - priceAxisWidthPx
    }

    private fun getScrollLimits(width: Float, zoom: Float, candleCount: Int): Pair<Float, Float> {
        val drawableWidth = getDrawableWidth(width)
        if (drawableWidth <= 0f) return 0f to 0f
        val candleWidth = zoom * (drawableWidth / 40f)
        val totalWidth = candleCount * candleWidth
        val minScroll = -(totalWidth - drawableWidth).coerceAtLeast(0f)
        return minScroll to 0f
    }

    fun onPan(deltaX: Float) {
        val kline = _klines.value
        if (kline is KlineState.Data) {
            val (min, max) = getScrollLimits(_canvasWidth.value, _zoomScale.value, kline.candles.size)
            _scrollOffset.update { (it + deltaX).coerceIn(min, max) }
        } else {
            _scrollOffset.update { it + deltaX }
        }
    }

    fun onZoom(scaleDelta: Float) {
        _zoomScale.update { (it * scaleDelta).coerceIn(0.5f, 5f) }
        // Ensure scroll offset remains valid after zoom change
        val kline = _klines.value
        if (kline is KlineState.Data) {
            val (min, max) = getScrollLimits(_canvasWidth.value, _zoomScale.value, kline.candles.size)
            _scrollOffset.update { it.coerceIn(min, max) }
        }
    }

    fun onCanvasSizeChanged(width: Float, height: Float) {
        val prevWidth = _canvasWidth.value
        _canvasWidth.value = width
        _canvasHeight.value = height

        // Phase 7.6.8: Cold-start viewport reconciliation
        if (prevWidth == 0f && width > 0f) {
            val kline = _klines.value
            if (kline is KlineState.Data && _scrollOffset.value == 0f) {
                val (min, _) = getScrollLimits(width, _zoomScale.value, kline.candles.size)
                _scrollOffset.value = min
            }
        } else {
            // Also clamp if size changed
            val kline = _klines.value
            if (kline is KlineState.Data) {
                val (min, max) = getScrollLimits(width, _zoomScale.value, kline.candles.size)
                _scrollOffset.update { it.coerceIn(min, max) }
            }
        }
    }

    fun onCandleSelected(openTime: Long?) {
        _selectedCandleOpenTime.value = openTime
    }

    init {
        _apiState.value = apiVerificationRepository.getRecord().state

        // Initial data sync
        viewModelScope.launch {
            combine(_selectedPair, _selectedTimeframe) { pair, tf -> pair to tf }
                .collectLatest { (pair, tf) ->
                    onMarketDataRebuild(pair, tf)
                }
        }

        // Phase S6.4: Configuration Reset Observation
        userSettingsRepository?.let { repo ->
            viewModelScope.launch {
                repo.configResetSignal.collect {
                    Log.i(TAG, "[CONFIG] Reset signal received. Rebuilding context.")
                    onMarketDataRebuild(_selectedPair.value, _selectedTimeframe.value)
                }
            }
        }
    }

    /**
     * 上下文是否就绪（用于阻断操作）。
     */
    val isContextReady = combine(_marketDataState, _strategyContextState) { md, sc ->
        md == MarketDataState.READY && sc == StrategyContextState.INITIALIZED
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun onNavigationTargetChange(target: NavigationTarget) {
        _navigationTarget.value = target
        // Auto-switch execution mode based on navigation target for convenience in this phase
        if (target == NavigationTarget.REAL) {
            _executionMode.value = TradeExecutionMode.REAL
        } else if (target == NavigationTarget.PAPER) {
            _executionMode.value = TradeExecutionMode.PAPER
        }
    }

    fun onStrategyChange(name: String) { _selectedStrategyName.value = name }

    fun onPairChange(pair: String) {
        _selectedPair.value = pair
    }

    private var lastSubscribedPair: String? = null
    private var tickerJob: Job? = null
    private var klineJob: Job? = null
    private var klineBuffer: KlineBuffer? = null
    private var lastLastOpenTime: Long = 0L

    private suspend fun onMarketDataRebuild(pair: String, timeframe: String) {
        // 100% Cancel existing flows (Instruction 7.4-final)
        tickerJob?.cancel()
        klineJob?.cancel()

        lastSubscribedPair?.let {
            Log.i(TAG, "[MARKET] unsubscribe $it")
        }

        // 立即重置状态，防止残影
        klineBuffer = null
        _klines.value = KlineState.Loading
        _selectedCandleOpenTime.value = null
        _marketDataState.value = MarketDataState.CONNECTING
        _strategyContextState.value = StrategyContextState.RESETTING
        _tickerState.value = TickerState(pair, 0.0, 2)

        // Unified Symbol Support Check (Instruction 7.4-final)
        val metadata = symbolRegistry.find { it.name == pair }
        val tickerSupported = marketDataService.isTickerSupported(pair)
        val klineSupported = marketDataService.isKlineSupported(pair)

        val isSupported = metadata != null && tickerSupported && klineSupported
        _symbolSupportState.value = if (isSupported) SymbolSupportState.SUPPORTED else SymbolSupportState.UNSUPPORTED

        if (!isSupported) {
            Log.w(TAG, "[CONTEXT] Symbol $pair is UNSUPPORTED. Subscription aborted.")
            _klines.value = KlineState.Error("暂不支持该交易对（无行情源）")
            _marketDataState.value = MarketDataState.READY
            _strategyContextState.value = StrategyContextState.INITIALIZED

            // Phase 7.4-CRITICAL: Reset params for unsupported symbols to prevent leak
            _maxLeverage.value = 1
            _leverage.value = 1
            _isSpotMode.value = true
            return
        }

        // Phase S6.5: Forced MOCK Protection
        val settings = userSettingsRepository?.getSettings()
        val apiConfigured = settings?.okxApi?.apiKey?.isNotEmpty() == true && settings?.okxApi?.secretKey?.isNotEmpty() == true

        // If API not configured, force MOCK source regardless of tickerSupported
        val effectiveSourceIsMock = if (!apiConfigured) {
            Log.w(TAG, "[CONFIG] API not configured. Forced fallback to MOCK protection.")
            true
        } else {
            tickerSupported
        }

        // --- Start of SUPPORTED path ---
        _isMockSource.value = effectiveSourceIsMock

        // Instruction 7.3-4: 动态最大倍率
        val newMax = if (pair.startsWith("BTC")) 125 else if (pair.startsWith("ETH")) 100 else 50
        _maxLeverage.value = newMax

        // Restore/Clamp leverage when switching to supported symbol
        if (_leverage.value > newMax || _leverage.value == 1) {
            _leverage.value = if (_isSpotMode.value) 1 else newMax
        }

        // Simulate reconstruction delay (7.4-B)
        delay(1000)

        _marketDataState.value = MarketDataState.READY
        _strategyContextState.value = StrategyContextState.INITIALIZED

        Log.i(TAG, "[CONTEXT] MarketData and StrategyContext REBUILT for $pair")
        Log.i(TAG, "[MARKET] subscribe $pair")
        lastSubscribedPair = pair

        val effectivePrecision = metadata?.pricePrecision ?: 2
        _tickerState.update { it.copy(precision = effectivePrecision) }

        // 1. 初始化新 Buffer
        klineBuffer = KlineBuffer(pair, timeframe)
        val buffer = klineBuffer!!

        // 2. Start Price subscription (Pure Ticker state)
        tickerJob = viewModelScope.launch {
            marketDataService.observeTicker(pair, timeProvider).collect { update ->
                _tickerState.update { it.copy(price = update.price, change24h = update.changePercentage) }
                // K-line updates are handled by klineJob through observeKlineBatches (Single Source of Truth)
            }
        }

        // 3. Start Kline Stream subscription
        klineJob = viewModelScope.launch {
            marketDataService.observeKlineBatches(pair, timeframe, timeProvider).collect { batch ->
                val mergedCandles = buffer.apply(batch)

                // Feed to simulation
                batch.candles.forEach { candle ->
                    simulationEngine?.onNewKline(candle.toKline())
                }

                // Auto-scroll logic moved to ViewModel (Phase 7.6)
                val currentLastOpenTime = mergedCandles.lastOrNull()?.openTime ?: 0L
                if (currentLastOpenTime > lastLastOpenTime && lastLastOpenTime != 0L) {
                    val width = _canvasWidth.value
                    if (width > 0) {
                        val candleWidth = _zoomScale.value * (width / 40f)
                        val isNearRightEdge = kotlin.math.abs(_scrollOffset.value) < candleWidth * 1.5f
                        if (isNearRightEdge) {
                            _scrollOffset.value -= candleWidth
                        }
                    }
                }
                lastLastOpenTime = currentLastOpenTime

                _klines.value = KlineState.Data(
                    symbol = pair,
                    timeframe = timeframe,
                    candles = mergedCandles,
                    isLive = mergedCandles.lastOrNull()?.isFinal == false,
                    anchor = batch.anchor
                )

                if (batch.isSnapshot) {
                    Log.i(TAG, "[CONTEXT] Snapshot READY for $pair. Transition to LIVE_UPDATING.")
                    lastLastOpenTime = currentLastOpenTime

                    val width = _canvasWidth.value
                    if (width > 0) {
                        val drawableWidth = width * 0.85f // 与 Snapshot 中 priceAxis safety zone 语义一致
                        val candleWidth = _zoomScale.value * (drawableWidth / 40f)
                        val totalWidth = mergedCandles.size * candleWidth

                        val minScroll = -(totalWidth - drawableWidth).coerceAtLeast(0f)
                        _scrollOffset.value = minScroll
                    } else {
                        // Canvas 尚未上报尺寸，安全 fallback
                        _scrollOffset.value = 0f
                    }
                }
            }
        }
    }

    /**
     * 指令 7.3-D: 现货/合约 互斥切换。
     */
    fun onTradingModeChange(isSpot: Boolean) {
        _isSpotMode.value = isSpot
        if (isSpot) {
            _leverage.value = 1 // 现货模式倍率为 1
        }
    }

    fun onLeverageChange(lev: Int) {
        if (!_isSpotMode.value) {
            // Instruction 7.3-4: Leverage must be Int, ensure clamped to max
            val clamped = lev.coerceIn(1, _maxLeverage.value)
            _leverage.value = clamped
        }
    }

    fun onTradeAmountChange(amount: String) { _tradeAmount.value = amount }

    fun onIntent(intent: TradingIntent) {
        val logParams = when (intent) {
            is TradingIntent.RunStrategy -> "name=RunStrategy mode=${_executionMode.value} side=${intent.side}"
            is TradingIntent.StopStrategy -> "name=StopStrategy attemptId=${intent.attemptId} closePositions=${intent.closePositions}"
            is TradingIntent.SwitchMode -> "name=SwitchMode mode=${intent.mode}"
            is TradingIntent.SelectStrategy -> "name=SelectStrategy name=${intent.name}"
            is TradingIntent.SelectPair -> "name=SelectPair pair=${intent.pair}"
            is TradingIntent.SearchPair -> "name=SearchPair query=${intent.query}"
            is TradingIntent.UpdateAmount -> "name=UpdateAmount amount=${intent.amount}"
            is TradingIntent.UpdateLeverage -> "name=UpdateLeverage leverage=${intent.leverage}"
            is TradingIntent.ToggleSpotMode -> "name=ToggleSpotMode isSpot=${intent.isSpot}"
            is TradingIntent.Navigate -> "name=Navigate target=${intent.target}"
            is TradingIntent.SelectTimeframe -> "name=SelectTimeframe timeframe=${intent.timeframe}"
            is TradingIntent.SelectCandle -> "name=SelectCandle openTime=${intent.openTime}"
            is TradingIntent.SaveCredentials -> "name=SaveCredentials"
            is TradingIntent.ConfirmTrade -> "name=ConfirmTrade"
            is TradingIntent.CancelTrade -> "name=CancelTrade"
            is TradingIntent.RequestIgnoreBatteryOptimizations -> "name=RequestIgnoreBatteryOptimizations"
        }
        Log.i(TAG, "[UI_INTENT] $logParams")

        when (intent) {
            is TradingIntent.RunStrategy -> {
                runGuardedExecution(intent.side)
            }
            is TradingIntent.StopStrategy -> {
                stopStrategy(intent.attemptId, intent.closePositions)
            }
            is TradingIntent.SwitchMode -> { _executionMode.value = intent.mode }
            is TradingIntent.SelectStrategy -> onStrategyChange(intent.name)
            is TradingIntent.SelectPair -> onPairChange(intent.pair)
            is TradingIntent.SearchPair -> { _symbolSearchQuery.value = intent.query }
            is TradingIntent.UpdateAmount -> onTradeAmountChange(intent.amount)
            is TradingIntent.UpdateLeverage -> onLeverageChange(intent.leverage)
            is TradingIntent.ToggleSpotMode -> onTradingModeChange(intent.isSpot)
            is TradingIntent.Navigate -> onNavigationTargetChange(intent.target)
            is TradingIntent.SelectTimeframe -> { _selectedTimeframe.value = intent.timeframe }
            is TradingIntent.SelectCandle -> { _selectedCandleOpenTime.value = intent.openTime }
            is TradingIntent.SaveCredentials -> saveApiCredentials()
            is TradingIntent.ConfirmTrade -> confirmTrade()
            is TradingIntent.CancelTrade -> cancelTrade()
            is TradingIntent.RequestIgnoreBatteryOptimizations -> requestIgnoreBatteryOptimizations()
        }
    }

    private fun requestIgnoreBatteryOptimizations() {
        val app = com.jqlh.lee.app.LeeApp.instance
        val intent = SystemUtils.getIgnoreBatteryOptimizationIntent(app)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
    }

    /**
     * 指令 7.1-b: 当前环境是否为确定性环境。
     */
    val isDeterministicEnv = timeProvider is DeterministicTimeProvider

    // 指令 5.2.5：仅显示主要尝试 (USER / CONFIRM_CONTINUE)
    val executionTimeline = historyRepository.observeRecords()
        .distinctUntilChanged()
        .map { records ->
            records.filter { it.role != AttemptRole.REPLAY }
        }

    // 指令 6.2: 暴露所有记录用于审计详情
    val allExecutionRecords = historyRepository.observeRecords().distinctUntilChanged()

    // 获取特定尝试的所有重放
    fun getReplaysFor(originalAttemptId: UUID) = historyRepository.observeRecords()
        .distinctUntilChanged()
        .map { records ->
            records.filter { it.role == AttemptRole.REPLAY && it.originalAttemptId == originalAttemptId }
        }

    // 指令 6.2: 暴露 Audit Journals
    val auditJournals = journalRepository.observeAll().distinctUntilChanged()

    /**
     * 指令 7.5-Markers: K 线标记投影 (SSOT: ExecutionRecord)。
     * 严格遵守「K 线标记显示的不可妥协规范表」。
     */
    val chartMarkers = combine(
        historyRepository.observeRecords(),
        _selectedPair,
        _navigationTarget,
        _virtualTime
    ) { records, currentPair, target, vTime ->
        // 1. Mode Isolation & Symbol Filtering (Red Line 1 & 10)
        val isReplayMode = (target == NavigationTarget.BACKTEST) // Assuming BACKTEST target drives Replay logic

        val filteredRecords = records.filter { it.symbol == currentPair }
            .filter {
                if (isReplayMode) it.role == AttemptRole.REPLAY
                else it.role != AttemptRole.REPLAY
            }
            .filter { it.createdAt <= vTime } // Red Line 8: Time Sovereignty

        // 2. Mapping logic (Red Line 2 & 4)
        filteredRecords.mapIndexedNotNull { index, record ->
            val type = when {
                record.status == ExecutionStatus.EXECUTED && record.signalType == "LONG" -> MarkerType.LONG_ENTRY
                record.status == ExecutionStatus.EXECUTED && record.signalType == "SHORT" -> MarkerType.SHORT_ENTRY
                record.status == ExecutionStatus.EXECUTED && record.signalType == "CLOSE" -> {
                    // Red Line 4: Trace back previous EXECUTED entry to determine side
                    val prevEntry = filteredRecords.take(index).findLast {
                        it.status == ExecutionStatus.EXECUTED &&
                        (it.signalType == "LONG" || it.signalType == "SHORT")
                    }
                    if (prevEntry?.signalType == "SHORT") MarkerType.SHORT_CLOSE else MarkerType.LONG_CLOSE
                }
                record.status == ExecutionStatus.DENIED_HARD_GATE -> MarkerType.BLOCKED
                else -> null // Red Line 2: Only show EXECUTED or HARD_GATE
            }

            if (type != null) {
                val label = when(type) {
                    MarkerType.LONG_ENTRY -> "B"
                    MarkerType.SHORT_ENTRY -> "S"
                    MarkerType.LONG_CLOSE, MarkerType.SHORT_CLOSE -> "平仓"
                    MarkerType.BLOCKED -> "X"
                }
                // Red Line 5: Anchor to createdAt
                PriceMarker(
                    timestamp = record.createdAt,
                    type = type,
                    label = label,
                    price = record.executionPrice?.toString() ?: "0.0"
                )
            } else null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * 指令 7.5-Stats-Restore: 统计数据投影（100% 事实推导）。
     * 过滤当前币种以防止历史串台。
     */
    val statistics = combine(
        historyRepository.observeRecords(),
        _selectedPair
    ) { records, currentPair ->
        val filtered = records.filter { it.symbol == currentPair }
        StatisticsCalculator.calculate(filtered, initialCapital = 10000.0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StatisticsSnapshot())

    private val _selectedAttemptId = MutableStateFlow<UUID?>(null)
    val selectedAttemptId = _selectedAttemptId.asStateFlow()

    fun selectAttempt(id: UUID?) {
        _selectedAttemptId.value = id
    }

    private val licenseManager = LocalLicenseManager()
    private val guard = SimpleExecutionGuard(licenseManager)

    private var currentStrategy: StrategyDefinition = StrategyFactory.createNew(
        "EMA_CROSS_BTC",
        null,
        EmaCrossParams(12, 26),
        isDeterministic = true,
        createdAt = timeProvider.now()
    )

    private var currentAttempt: ExecutionAttempt? = null

    fun onApiKeyChange(newApiKey: String) { _apiKey.value = newApiKey }
    fun onSecretKeyChange(newSecretKey: String) { _secretKey.value = newSecretKey }
    fun onPassphraseChange(newPassphrase: String) { _passphrase.value = newPassphrase }

    fun onShortPeriodChange(newVal: String) {
        _shortPeriod.value = newVal
        updateStrategy()
    }
    fun onLongPeriodChange(newVal: String) {
        _longPeriod.value = newVal
        updateStrategy()
    }

    private fun updateStrategy() {
        val short = _shortPeriod.value.toIntOrNull() ?: 12
        val long = _longPeriod.value.toIntOrNull() ?: 26
        currentStrategy = StrategyFactory.createNew(
            "EMA_CROSS_BTC",
            currentStrategy,
            EmaCrossParams(short, long),
            isDeterministic = true,
            createdAt = timeProvider.now()
        )
    }

    fun toggleExecutionMode() {
        _executionMode.value = if (_executionMode.value == TradeExecutionMode.REAL) TradeExecutionMode.PAPER else TradeExecutionMode.REAL
    }

    fun saveApiCredentials() {
        inMemoryProvider.save(_apiKey.value, _secretKey.value, _passphrase.value)
        val record = ApiVerificationRecord(ApiVerificationState.VERIFIED, "MOCK_FINGERPRINT")
        apiVerificationRepository.setRecord(record)
        _apiState.value = record.state
        Log.i(TAG, "[UI] API credentials saved and marked as VERIFIED")
    }

    /**
     * 运行受保护的交易流程 (USER 尝试)。
     * 指令 Phase 7.4-final: 启动前行情前置校验。
     */
    fun runGuardedExecution(side: StrategySignal = StrategySignal.LONG) {
        // 1. 硬性支持校验
        if (_symbolSupportState.value != SymbolSupportState.SUPPORTED) {
            _executionUiState.value = ExecutionUiState.Failed("暂不支持该交易对（无行情源）", UserFacingReasonMapper.fromBlockedReason(null, "UNSUPPORTED_SYMBOL"))
            return
        }

        // 2. 状态 Ready 校验
        if (_marketDataState.value != MarketDataState.READY) {
            _executionUiState.value = ExecutionUiState.Failed("行情连接中，请稍后", UserFacingReasonMapper.fromBlockedReason(null, "MARKET_NOT_READY"))
            return
        }

        val kline = _klines.value
        if (kline !is KlineState.Data || kline.candles.isEmpty()) {
            _executionUiState.value = ExecutionUiState.Failed("K 线数据加载中", UserFacingReasonMapper.fromBlockedReason(null, "KLINE_NOT_READY"))
            return
        }

        viewModelScope.launch {
            // User action initiated: start engine runtime service
            val app = com.jqlh.lee.app.LeeApp.instance
            EngineRuntimeController.start(app)

            val attemptId = UUID.randomUUID()

            _executionUiState.value = ExecutionUiState.Executing(attemptId)

            val testSignal = TradeSignal(_selectedPair.value, side, _tradeAmount.value.ifEmpty { "0.01" }, _leverage.value.toInt())

            // 指令 S7-04: 捕获信号来源快照 (UI 模拟)
            val signalSource = SignalSourceSnapshot(
                signalId = UUID.randomUUID(),
                barIds = listOf("MOCK_BAR_1"),
                dataHash = "MOCK_HASH",
                marketDataVersion = "v1"
            )

            val apiRecord = apiVerificationRepository.getRecord()
            val snapshot = GateSnapshot(
                apiState = apiRecord.state,
                licenseStatus = licenseManager.getStatus(),
                requiresHumanConfirmation = true,
                apiFingerprint = apiRecord.fingerprint,
                frozen = false, // 指令 6.1-b: USER 初始快照必须处于未冻结状态以允许判定
                status = SnapshotStatus.NOT_FROZEN,
                source = SnapshotSource.REALTIME,
                timestamp = timeProvider.now(),
                signalSource = signalSource
            )

            val riskSnapshot = RiskSnapshot(
                maxOrderSize = 1.0,
                maxNotional = 10000.0,
                maxOpenPositions = 5,
                strategyRiskCap = 5000.0,
                currentOpenPositions = 0,
                currentStrategyNotional = 0.0
            )

            val attempt = ExecutionAttempt(
                id = attemptId,
                signal = testSignal,
                strategyDefinition = currentStrategy,
                gateSnapshot = snapshot,
                signalSnapshot = SignalSnapshot.fromTradeSignal(testSignal, timeProvider),
                riskSnapshot = riskSnapshot,
                executionMode = _executionMode.value,
                role = AttemptRole.USER
            )

            currentAttempt = attempt
            historyRepository.saveAttempt(attempt)

            // 指令 8.2: 统一路径 - USER 模式也通过 Runner 执行
            val runner = getRunner(AttemptRole.USER)
            val result = runner.executeAndVerifyExisting(attempt, AttemptRole.USER)
            handleExecutionResult(result, attempt, AttemptRole.USER, timeProvider)
        }
    }

    /**
     * 指令 8.2: 统一 Runner 获取入口。
     */
    private fun getRunner(role: AttemptRole, injectedTimeProvider: TimeProvider? = null): StrategyRunner {
        val effectiveTimeProvider = injectedTimeProvider ?: timeProvider
        val guardedCredentialProvider = GuardedApiCredentialProvider(delegate = inMemoryProvider)
        val humanConfirmationGate = HumanConfirmationGate(confirmationStore)

        val guardedExecutor = GuardedTradeExecutor(
            delegateProvider = {
                OkxTradeExecutor(credentialProvider = guardedCredentialProvider)
            },
            guard = guard,
            licenseManager = licenseManager,
            safetyGate = safetyGate,
            humanConfirmationGate = humanConfirmationGate,
            apiVerificationRepository = apiVerificationRepository,
            confirmationStore = confirmationStore,
            historyRepository = historyRepository,
            journalRepository = journalRepository,
            timeProvider = effectiveTimeProvider
        )

        return StrategyRunner(
            strategy = com.jqlh.lee.app.domain.strategy.impl.EmaCrossStrategy(
                EmaCrossParams(
                    shortPeriod.value.toIntOrNull() ?: 12,
                    longPeriod.value.toIntOrNull() ?: 26
                )
            ),
            klineSeries = KlineSeries(), // UI 触发的单次尝试使用临时 Series
            tradeExecutor = guardedExecutor,
            timeProvider = effectiveTimeProvider,
            symbol = _selectedPair.value,
            size = _tradeAmount.value,
            leverage = _leverage.value,
            role = role,
            strategyDefinition = currentStrategy
        )
    }

    /**
     * 指令 8.2: 统一执行结果处理逻辑，从 executeAttempt 中剥离。
     */
    private fun handleExecutionResult(
        result: ExecutionResult,
        attempt: ExecutionAttempt,
        role: AttemptRole,
        effectiveTimeProvider: TimeProvider
    ) {
        when (result) {
            is ExecutionResult.NeedHumanConfirmation -> {
                _executionUiState.value = ExecutionUiState.AwaitingConfirmation(attempt.signal, attempt.id)
                Log.i(TAG, "[UI] Waiting for confirmation for attempt: ${attempt.id}")
            }
            is ExecutionResult.Allowed -> {
                _executionUiState.value = ExecutionUiState.Success(result.locks, attempt.id)

                // Phase 7.5-RunningState: Only now create StrategyInstance
                if (role == AttemptRole.USER || role == AttemptRole.CONFIRM_CONTINUE) {
                    val rootId = attempt.originalAttemptId ?: attempt.id

                    val record = historyRepository.getRecordByAttemptId(attempt.id)
                    val execPrice = record?.price ?: tickerState.value.price

                    val newInstance = StrategyInstance(
                        attemptId = rootId,
                        symbol = attempt.signal.symbol,
                        side = attempt.signal.side,
                        mode = attempt.executionMode,
                        leverage = attempt.signal.leverage ?: 1,
                        size = attempt.signal.size,
                        entryPrice = execPrice,
                        createdAt = effectiveTimeProvider.now()
                    )
                    _activeStrategies.update { current ->
                        if (current.any { it.attemptId == rootId }) current else current + newInstance
                    }
                    Log.i(TAG, "[RUNNING STATE] StrategyInstance activated for rootId=$rootId (executing attemptId=${attempt.id})")
                    saveEngineSnapshot()

                    // Ensure runtime service is running when strategy is active
                    val app = com.jqlh.lee.app.LeeApp.instance
                    EngineRuntimeController.start(app)
                }

                currentAttempt = null
            }
            is ExecutionResult.Denied -> {
                _executionUiState.value = ExecutionUiState.Denied(result.technicalReason, result.reason, attempt.id)
                currentAttempt = null
            }
            is ExecutionResult.Failed -> {
                // 指令 7.2: 映射 Failed 结果到用户级翻译
                val userFacing = UserFacingReasonMapper.fromBlockedReason(null, result.message)
                _executionUiState.value = ExecutionUiState.Failed(result.message, userFacing, attempt.id)
                currentAttempt = null
            }
        }
    }


    /**
     * 用户确认交易。
     * 指令 5.2.3: User confirmation must NOT create a new USER attempt.
     */
    fun confirmTrade() {
        val attempt = currentAttempt ?: return
        val uiState = _executionUiState.value
        if (uiState !is ExecutionUiState.AwaitingConfirmation) return

        viewModelScope.launch {
            // 存入 Token
            confirmationStore.put(
                signalHash = attempt.signal.hash(),
                attemptId = attempt.id,
                strategyId = currentStrategy.strategyId,
                strategyVersion = currentStrategy.version,
                strategyFingerprint = currentStrategy.fingerprint,
                ttlMillis = 30000,
                timeProvider = timeProvider
            )

            // 继续该尝试
            continueAttempt(attempt.id)
        }
    }

    private suspend fun continueAttempt(originalAttemptId: UUID) {
        val originalAttempt = historyRepository.getAttempt(originalAttemptId) ?: run {
            Log.e(TAG, "[LIFE-CYCLE] Cannot find original attempt to continue: $originalAttemptId")
            return
        }

        // 指令 6.1-b.2: 从历史记录中提取判定事实并冻结快照
        val record = historyRepository.getRecordByAttemptId(originalAttemptId)
        val frozenSnapshot = originalAttempt.gateSnapshot.copy(
            licenseResult = record?.licenseResult ?: GateResult.ALLOW,
            riskResult = record?.riskResult ?: GateResult.ALLOW,
            confirmationResult = GateResult.PENDING
        ).freeze(
            decision = GateResult.ALLOW,
            source = SnapshotSource.SNAPSHOT,
            timeSourceType = timeProvider.sourceType,
            frozenAt = timeProvider.now()
        )

        // 创建 CONFIRM_CONTINUE 尝试，关联 original 和 parent
        val continueAttempt = originalAttempt.copy(
            id = UUID.randomUUID(),
            gateSnapshot = frozenSnapshot,
            originalAttemptId = originalAttemptId,
            parentAttemptId = originalAttemptId,
            role = AttemptRole.CONFIRM_CONTINUE
        )

        currentAttempt = continueAttempt
        historyRepository.saveAttempt(continueAttempt)

        // 指令 8.2: 统一路径 - CONFIRM_CONTINUE 模式也通过 Runner 执行
        val runner = getRunner(AttemptRole.CONFIRM_CONTINUE)
        val result = runner.executeAndVerifyExisting(continueAttempt, AttemptRole.CONFIRM_CONTINUE)
        handleExecutionResult(result, continueAttempt, AttemptRole.CONFIRM_CONTINUE, timeProvider)
    }

    fun cancelTrade() {
        currentAttempt = null
        _executionUiState.value = ExecutionUiState.Idle
    }

    fun stopStrategy(attemptId: UUID, closePositions: Boolean) {
        val instance = _activeStrategies.value.find { it.attemptId == attemptId }
        instance?.let {
            // Append JournalEvent.StrategyStopped before snapshot
            appendStrategyStoppedJournal(it)
        }
        _activeStrategies.update { it.filter { instance -> instance.attemptId != attemptId } }
        Log.i(TAG, "[STRATEGY] Strategy instance stopped: $attemptId, closePositions=$closePositions")
        saveEngineSnapshot()

        // If no more active strategies, optionally stop service (or keep it running depending on policy)
        // For now, we keep it running if it was started, or stop it if empty
        if (_activeStrategies.value.isEmpty()) {
             val app = com.jqlh.lee.app.LeeApp.instance
             EngineRuntimeController.stop(app)
        }
    }

    private fun appendStrategyStoppedJournal(instance: StrategyInstance) {
        // Attempt to find original journal to replicate metadata
        val originalJournal = journalRepository.findByAttemptId(instance.attemptId)
        if (originalJournal != null) {
            val stopJournal = originalJournal.copy(
                executionResult = ExecutionOutcome.STRATEGY_STOPPED,
                timestamp = timeProvider.now()
            )
            journalRepository.append(stopJournal)
            Log.i(TAG, "[JOURNAL] StrategyStopped event appended for attemptId=${instance.attemptId}")
        }
    }

    /**
     * 🎯 触发引擎快照保存 (Phase 8.4)
     */
    private fun saveEngineSnapshot() {
        try {
            val app = com.jqlh.lee.app.LeeApp.instance
            val currentEquity = _accountSnapshot.value.totalEquity.toDoubleOrNull() ?: 10000.0
            val currentPos = _activeStrategies.value.firstOrNull()?.let {
                PositionState(
                    symbol = it.symbol,
                    side = it.side.name,
                    quantity = it.size.toDoubleOrNull() ?: 0.0,
                    entryPrice = it.entryPrice,
                    entryTime = it.createdAt,
                    rootAttemptId = it.attemptId
                )
            }
            val snapshot = EngineSessionSnapshot(
                lastProcessedCandleTime = lastLastOpenTime,
                accountEquity = currentEquity,
                openPosition = currentPos,
                pendingAttemptId = null,
                createdAt = timeProvider.now()
            )
            app.recoveryManager.saveSnapshot(snapshot)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save engine snapshot", e)
        }
    }

    fun replayAttempt(record: ExecutionRecord) {
        viewModelScope.launch {
            val triggeringAttempt = historyRepository.getAttempt(record.attemptId) ?: run {
                Log.e(TAG, "Cannot find triggering attempt for replay: ${record.attemptId}")
                return@launch
            }

            // 指令 6.1-b.3: Replay 强制使用冻结快照，源自历史事实
            // 指令 7.1-b: 严格使用原快照时间
            val frozenSnapshot = triggeringAttempt.gateSnapshot.copy(
                licenseResult = record.licenseResult,
                riskResult = record.riskResult,
                confirmationResult = record.confirmationResult
            ).freeze(
                decision = if (record.status == ExecutionStatus.EXECUTED) GateResult.ALLOW else GateResult.DENY,
                isDeterministic = true,
                source = SnapshotSource.SNAPSHOT,
                frozenAt = triggeringAttempt.gateSnapshot.timestamp
            )

            // Replay always in PAPER mode for safety
            val replayAttempt = triggeringAttempt.copy(
                id = UUID.randomUUID(),
                gateSnapshot = frozenSnapshot,
                executionMode = TradeExecutionMode.PAPER,
                originalAttemptId = triggeringAttempt.originalAttemptId ?: triggeringAttempt.id,
                parentAttemptId = triggeringAttempt.id,
                role = AttemptRole.REPLAY
            )

            // 指令 7.1-b: REPLAY 显式注入 DeterministicTimeProvider
            val replayTimeProvider = DeterministicTimeProvider.from(frozenSnapshot)

            historyRepository.saveAttempt(replayAttempt)

            // 指令 8.2: 统一路径 - REPLAY 模式强制通过 Runner 执行
            val runner = getRunner(AttemptRole.REPLAY, replayTimeProvider)
            val result = runner.executeAndVerifyExisting(replayAttempt, AttemptRole.REPLAY)
            handleExecutionResult(result, replayAttempt, AttemptRole.REPLAY, replayTimeProvider)
        }
    }

    /**
     * 指令 7.1-b: 策略回测入口（示例）。
     */
    fun backtestAttempt() {
        viewModelScope.launch {
            // Mock backtest data for demonstration
            val testSignal = TradeSignal("BTC-USDT", StrategySignal.LONG, "0.1", 10)
            val snapshot = GateSnapshot.allPass().copy(
                timestamp = 0L,
                source = SnapshotSource.REALTIME
            ).freeze(
                decision = GateResult.ALLOW,
                source = SnapshotSource.SNAPSHOT,
                timeSourceType = SnapshotSource.SNAPSHOT,
                frozenAt = 0L
            )

            val attempt = ExecutionAttempt(
                id = UUID.randomUUID(),
                signal = testSignal,
                strategyDefinition = currentStrategy.copy(isDeterministic = true),
                gateSnapshot = snapshot,
                signalSnapshot = SignalSnapshot.fromTradeSignal(testSignal, DeterministicTimeProvider(snapshot.timestamp)),
                riskSnapshot = RiskSnapshot(
                    maxOrderSize = 1.0,
                    maxNotional = 10000.0,
                    maxOpenPositions = 5,
                    strategyRiskCap = 5000.0,
                    currentOpenPositions = 0,
                    currentStrategyNotional = 0.0
                ),
                executionMode = TradeExecutionMode.PAPER,
                role = AttemptRole.BACKTEST
            )

            // 指令 7.1-b: BACKTEST 显式注入 DeterministicTimeProvider
            val btTimeProvider = DeterministicTimeProvider.from(snapshot)

            historyRepository.saveAttempt(attempt)

            // 指令 8.2: 统一路径 - BACKTEST 模式强制通过 Runner 执行
            val runner = getRunner(AttemptRole.BACKTEST, btTimeProvider)
            val result = runner.executeAndVerifyExisting(attempt, AttemptRole.BACKTEST)
            handleExecutionResult(result, attempt, AttemptRole.BACKTEST, btTimeProvider)
        }
    }

    /**
     * K-line UI Snapshot calculation (Phase 7.6).
     * Performs all geometry calculations on Dispatchers.Default.
     */
    private val klineSnapshot: Flow<KlineUiSnapshot> = combine(
        _klines,
        _scrollOffset,
        _zoomScale,
        _canvasWidth,
        _canvasHeight,
        chartMarkers,
        indicators
    ) { args ->
        val klineState = args[0] as KlineState
        val scroll = args[1] as Float
        val zoom = args[2] as Float
        val width = args[3] as Float
        val height = args[4] as Float
        val markers = args[5] as List<PriceMarker>
        val inds = args[6] as Map<String, List<Double?>>

        // Section 3.2: Cold start fix - strictly return empty if size is 0
        if (klineState !is KlineState.Data || width <= 0f || height <= 0f) {
            return@combine KlineUiSnapshot()
        }

        val candles = klineState.candles
        if (candles.isEmpty()) return@combine KlineUiSnapshot()

        // Phase 7.6.7: Geometry Truth - Introduce chartHeight
        // Canvas height includes X axis labels. Plot area should exclude them.
        val density = (width / 360f).coerceAtLeast(1f)
        val xAxisHeightPx = 24f * density
        val chartHeight = (height - xAxisHeightPx).coerceAtLeast(1f)

        val drawableWidth = getDrawableWidth(width)

        val baseCandleWidth = drawableWidth / 40f
        val candleWidth = zoom * baseCandleWidth
        val totalWidth = candles.size * candleWidth

        // Phase 7.6.7: scrollOffset is already clamped in ViewModel.onPan
        val effectiveScroll = scroll

        val visibleStartIndex = ((-effectiveScroll) / candleWidth).toInt().coerceIn(0, candles.size - 1)
        val visibleEndIndex = ((drawableWidth - effectiveScroll) / candleWidth).toInt().coerceIn(0, candles.size - 1)

        // Phase 7.6.9: Vertical autoscale – include ONLY visible drawable price semantics
        val priceCandidates = mutableListOf<Double>()
        val closedBars = candles.filter { it.isFinal }

        for (i in visibleStartIndex..visibleEndIndex) {
            val candle = candles[i]
            priceCandidates += candle.high
            priceCandidates += candle.low

            // Indicators
            if (candle.isFinal) {
                val closedIdx = closedBars.indexOf(candle)
                if (closedIdx != -1) {
                    inds.values.forEach { values ->
                        values.getOrNull(closedIdx)?.let { priceCandidates += it }
                    }
                }
            }

            // Markers for this candle
            markers.forEach { marker ->
                if (marker.timestamp >= candle.openTime && marker.timestamp < candle.closeTime) {
                    priceCandidates += when (marker.type) {
                        MarkerType.LONG_ENTRY, MarkerType.LONG_CLOSE -> candle.low
                        else -> candle.high
                    }
                }
            }
        }

        // 4. Anchor price
        klineState.anchor?.let { priceCandidates += it.currentPrice }

        // Safety fallback
        val rawMin = priceCandidates.minOrNull() ?: candles[visibleStartIndex].low
        val rawMax = priceCandidates.maxOrNull() ?: candles[visibleStartIndex].high

        // Price-based padding (2%)
        val padding = (rawMax - rawMin).coerceAtLeast(0.00000001) * 0.02

        val chartMin = rawMin - padding
        val chartMax = rawMax + padding
        val finalRange = (chartMax - chartMin).coerceAtLeast(0.00000001)

        val candleRenders = (visibleStartIndex..visibleEndIndex).map { actualIndex ->
            val candle = candles[actualIndex]
            val x = actualIndex * candleWidth + effectiveScroll

            CandleRender(
                openTime = candle.openTime,
                x = x,
                // Phase 7.6.7: Map to chartHeight & Clamp (Phase 7.6.10)
                openY = (chartHeight - ((candle.open - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight),
                highY = (chartHeight - ((candle.high - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight),
                lowY = (chartHeight - ((candle.low - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight),
                closeY = (chartHeight - ((candle.close - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight),
                isBullish = candle.close >= candle.open,
                isFinal = candle.isFinal
            )
        }.toImmutableList()

        val stepCount = 5
        val priceStep = finalRange / stepCount
        val precision = when {
            chartMax < 0.001 -> 8
            chartMax < 1.0 -> 5
            chartMax < 10.0 -> 4
            else -> 2
        }
        val yLabels = (0..stepCount).map { i ->
            val price = chartMin + i * priceStep
            val y = (chartHeight - ((price - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight)
            // Section 3.3: Position labels in the safety zone (drawableWidth + margin)
            PriceLabel(
                price = String.format(Locale.US, "%.${precision}f", price),
                x = drawableWidth + (4f * density),
                y = y
            )
        }.toImmutableList()

        val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
        val xLabelStep = 10
        val xLabels = mutableListOf<TimeLabel>()
        for (actualIndex in visibleStartIndex..visibleEndIndex) {
            val candle = candles[actualIndex]
            if (actualIndex % xLabelStep == 0) {
                val x = actualIndex * candleWidth + effectiveScroll
                xLabels.add(TimeLabel(timeFormat.format(Date(candle.openTime)), x))
            }
        }

        val markerRenders = markers.mapNotNull { marker ->
            val candleIndex = candles.indexOfFirst { it.openTime <= marker.timestamp && it.closeTime > marker.timestamp }
            if (candleIndex != -1) {
                val candle = candles[candleIndex]
                val x = candleIndex * candleWidth + effectiveScroll + (candleWidth * 0.35f)
                if (x < -50f || x > width + 50f) return@mapNotNull null

                val basePrice = when(marker.type) {
                    MarkerType.LONG_ENTRY, MarkerType.LONG_CLOSE -> candle.low
                    else -> candle.high
                }
                val baseY = (chartHeight - ((basePrice - chartMin) / finalRange * chartHeight).toFloat())
                val offsetPx = when(marker.type) {
                    MarkerType.LONG_ENTRY -> 30f
                    MarkerType.LONG_CLOSE -> 60f
                    MarkerType.SHORT_ENTRY -> -30f
                    MarkerType.SHORT_CLOSE -> -60f
                    else -> 0f
                }

                MarkerRender(
                    x = x,
                    y = (baseY + offsetPx).coerceIn(0f, chartHeight),
                    label = marker.label,
                    color = when(marker.type) {
                        MarkerType.LONG_ENTRY, MarkerType.LONG_CLOSE -> 0xFF30E87A
                        MarkerType.SHORT_ENTRY, MarkerType.SHORT_CLOSE -> 0xFFFF5252
                        MarkerType.BLOCKED -> 0xFF808080
                    },
                    type = marker.type
                )
            } else null
        }.toImmutableList()

        val indicatorRenders = inds.map { (name, values) ->
            val closedBars = candles.filter { it.isFinal }
            val points = mutableListOf<IndicatorPoint>()
            for (i in values.indices) {
                val p = values[i] ?: continue
                val closedBar = closedBars.getOrNull(i) ?: continue
                val idx = candles.indexOf(closedBar)
                if (idx == -1) continue

                val x = idx * candleWidth + effectiveScroll + (candleWidth * 0.35f)
                if (x < -50f || x > width + 50f) continue

                val y = (chartHeight - ((p - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight)
                points.add(IndicatorPoint(x, y))
            }
            IndicatorRender(
                name = name,
                points = points.toImmutableList(),
                color = if (name == "MA7") 0xFFF9A825 else 0xFF00FFFF
            )
        }.toImmutableList()

        val anchor = klineState.anchor
        val priceAnchorY = anchor?.let { a ->
            (chartHeight - ((a.currentPrice - chartMin) / finalRange * chartHeight).toFloat()).coerceIn(0f, chartHeight)
        }
        val timeAnchorX = anchor?.let { a ->
            val lastIdx = candles.size - 1
            lastIdx * candleWidth + effectiveScroll + (a.xRatio * candleWidth * 0.7f)
        }

        KlineUiSnapshot(
            candles = candleRenders,
            yAxisLabels = yLabels,
            xAxisLabels = xLabels.toImmutableList(),
            markers = markerRenders,
            indicators = indicatorRenders,
            priceAnchorY = priceAnchorY,
            timeAnchorX = timeAnchorX,
            scrollOffset = effectiveScroll,
            zoomScale = zoom,
            chartMax = chartMax,
            chartMin = chartMin,
            finalRange = finalRange,
            chartHeight = chartHeight
        )
    }.flowOn(Dispatchers.Default)

    private val marketUiState = combine(
        _selectedPair,
        _tickerState,
        dailyPriceChange,
        isSymbolSupported,
        _isMockSource,
        filteredSymbols,
        _symbolSearchQuery
    ) { args ->
        MarketUiState(
            args[0] as String,
            args[1] as TickerState,
            args[2] as DailyPriceChange?,
            args[3] as Boolean,
            args[4] as Boolean,
            (args[5] as List<String>).toImmutableList(),
            args[6] as String
        )
    }.flowOn(Dispatchers.Default)

    private val klineUiState = combine(
        _selectedTimeframe,
        _klines,
        selectedCandleInfo,
        _selectedCandleOpenTime,
        indicators,
        chartMarkers,
        klineSnapshot
    ) { args ->
        KlineUiState(
            args[0] as String,
            args[1] as KlineState,
            args[2] as SelectedCandleInfo?,
            args[3] as Long?,
            args[4] as Map<String, List<Double?>>,
            args[5] as List<PriceMarker>,
            args[6] as KlineUiSnapshot
        )
    }.flowOn(Dispatchers.Default)

    private val strategyUiState = combine(
        _selectedStrategyName,
        availableBalance,
        _tradeAmount,
        _isSpotMode,
        _leverage,
        _maxLeverage,
        _activeStrategies,
        statistics,
        _executionUiState,
        _isIgnoringBatteryOptimizations
    ) { args ->
        StrategyUiState(
            args[0] as String,
            args[1] as String,
            args[2] as String,
            args[3] as Boolean,
            args[4] as Int,
            args[5] as Int,
            (args[6] as List<StrategyInstance>).toImmutableList(),
            args[7] as StatisticsSnapshot,
            args[8] as ExecutionUiState,
            args[9] as Boolean
        )
    }.flowOn(Dispatchers.Default)

    /**
     * Unified Trading UI State (Phase 7.6-Refactor).
     * All sub-states are combined and computed on Dispatchers.Default.
     */
    val uiState: StateFlow<TradingUiState> = combine(
        marketUiState,
        klineUiState,
        strategyUiState,
        executionTimeline,
        isContextReady,
        _apiState
    ) { args: Array<Any> ->
        TradingUiState(
            market = args[0] as MarketUiState,
            kline = args[1] as KlineUiState,
            strategy = args[2] as StrategyUiState,
            executions = (args[3] as List<ExecutionRecord>).toImmutableList(),
            isContextReady = args[4] as Boolean,
            apiState = args[5] as ApiVerificationState
        )
    }.flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TradingUiState())
}
