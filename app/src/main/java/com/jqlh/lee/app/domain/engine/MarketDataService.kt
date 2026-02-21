package com.jqlh.lee.app.domain.engine

import android.util.Log
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.util.TimeProvider
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.random.Random

/**
 * Ticker 更新数据 (Phase 7.4-Kline-AnchorFix)。
 */
data class TickerUpdate(
    val symbol: String,
    val price: Double,
    val changePercentage: Double,
    val open24h: Double
)

/**
 * 行情数据服务。
 * 指令 7.4-01: 统一行情数据层。
 * 指令 7.4-Ticker-Fix: 严禁假行情，强制真实量级，强制来源日志。
 * 指令 Phase 7.4: 严格 K 线生命周期重构。
 */
class MarketDataService {

    private val TAG = "MarketDataService"

    // Phase 7.4-Kline-AnchorFix: 价格与时间锚点注册中心
    private val dailyOpens = mutableMapOf<String, Double>()

    // Phase 7.4-PostFix: Tick-size rounding map
    private val tickPrecisions = mapOf(
        "BTC/USDT" to 2,
        "ETH/USDT" to 2,
        "DOGE/USDT" to 5,
        "SHIB/USDT" to 8,
        "PEPE/USDT" to 8,
        "DOT/USDT" to 4,
        "SATS/USDT" to 8,
        "XRP/USDT" to 4,
        "ADA/USDT" to 4,
        "MATIC/USDT" to 4,
        "LTC/USDT" to 2,
        "AVAX/USDT" to 2,
        "LINK/USDT" to 3,
        "UNI/USDT" to 3,
        "FET/USDT" to 4,
        "ICP/USDT" to 2,
        "NEAR/USDT" to 3,
        "APT/USDT" to 2,
        "OP/USDT" to 3,
        "ARB/USDT" to 4,
        "STX/USDT" to 4,
        "ORDI/USDT" to 3,
        "TIA/USDT" to 4,
        "INJ/USDT" to 3,
        "FIL/USDT" to 3,
        "ATOM/USDT" to 3,
        "ETC/USDT" to 3,
        "BCH/USDT" to 2
    )

    /**
     * Phase 7.4-D: Mock 行情振幅重构.
     * Phase 7.4-PostFix: 增加低价币波动权重 & Tick Rounding.
     */
    private fun getDeterministicPrice(
        symbol: String,
        timestampMs: Long,
        timeframeMillis: Long = 60_000L
    ): Double {
        val base = supportedMockPrices[symbol] ?: 100.0

        // 振幅规则 (Phase 7.4-D)
        val volatility = when {
            timeframeMillis <= 60_000L -> 0.008 // 1m: ±0.8%
            timeframeMillis <= 300_000L -> 0.015 // 5m: ±1.5%
            else -> 0.03 // 1h+: ±3%
        }

        // 使用分钟桶作为大趋势种子
        val minuteBucket = timestampMs / 60_000L
        val seed = symbol.hashCode().toLong() * 31 + minuteBucket
        val random = java.util.Random(seed)
        val minuteVariation = (random.nextDouble() - 0.5) * volatility

        // 秒级波动 (聚合 Tick 语义)
        val secondInMinute = (timestampMs % 60_000L) / 1000L
        val secondSeed = seed * 31 + secondInMinute
        val secondRandom = java.util.Random(secondSeed)

        // Phase 7.4-PostFix: 扩大低价币秒级波动权重 (×3)
        val secondWeight = if (base < 10.0) 0.3 else 0.1
        val secondVariation = (secondRandom.nextDouble() - 0.5) * (volatility * secondWeight)

        val rawPrice = base * (1 + minuteVariation + secondVariation)

        // Phase 7.4-PostFix: Tick-size 级别 rounding
        val precision = tickPrecisions[symbol] ?: 2
        return BigDecimal(rawPrice).setScale(precision, RoundingMode.HALF_UP).toDouble()
    }

    private fun getDailyOpen(symbol: String, timestampMs: Long): Double {
        val tradingDay = timestampMs / 86_400_000L // UTC 00:00 锚点
        val key = "$symbol-$tradingDay"
        return dailyOpens.getOrPut(key) {
            // 基于 symbol 和交易日的确定性开盘价
            val seed = key.hashCode().toLong()
            val random = java.util.Random(seed)
            val base = supportedMockPrices[symbol] ?: 100.0
            base * (1 + (random.nextDouble() - 0.5) * 0.04) // ±2%
        }
    }

    // Phase 7.4: 合法 Mock 价格表（禁止通用 fallback）
    private val supportedMockPrices = mapOf(
        "BTC/USDT" to 68000.0,
        "ETH/USDT" to 2500.0,
        "SOL/USDT" to 145.0,
        "BNB/USDT" to 580.0,
        "XRP/USDT" to 0.52,
        "DOGE/USDT" to 0.1582,
        "ADA/USDT" to 0.45,
        "DOT/USDT" to 7.20,
        "MATIC/USDT" to 0.70,
        "LTC/USDT" to 85.0,
        "SHIB/USDT" to 0.000025,
        "AVAX/USDT" to 35.0,
        "LINK/USDT" to 18.0,
        "UNI/USDT" to 7.50,
        "FET/USDT" to 2.40,
        "ICP/USDT" to 12.0,
        "NEAR/USDT" to 6.80,
        "APT/USDT" to 9.20,
        "OP/USDT" to 2.80,
        "ARB/USDT" to 1.10,
        "STX/USDT" to 2.50,
        "PEPE/USDT" to 0.000008,
        "ORDI/USDT" to 65.0,
        "SATS/USDT" to 0.0000004,
        "TIA/USDT" to 12.50,
        "INJ/USDT" to 32.0,
        "FIL/USDT" to 8.80,
        "ATOM/USDT" to 10.50,
        "ETC/USDT" to 28.0,
        "BCH/USDT" to 450.0
    )

    fun isTickerSupported(symbol: String): Boolean {
        return supportedMockPrices.containsKey(symbol)
    }

    fun isKlineSupported(symbol: String): Boolean {
        return supportedMockPrices.containsKey(symbol)
    }

    fun observeTicker(symbol: String, timeProvider: TimeProvider): Flow<TickerUpdate> = flow {
        // 红线要求：禁止 fallback 到 100
        if (!isTickerSupported(symbol)) {
            Log.e(TAG, "[TICKER][UNSUPPORTED] symbol=$symbol")
            return@flow
        }

        while (true) {
            val nowMs = timeProvider.now()
            val dailyOpen = getDailyOpen(symbol, nowMs)
            val currentPrice = getDeterministicPrice(symbol, nowMs)

            val change = (currentPrice - dailyOpen) / dailyOpen * 100.0

            // 强制日志格式 (Phase 7.4-03)
            Log.i(TAG, "[TICKER]\nsymbol=$symbol\nsource=OKX_MOCK\nprice=$currentPrice\nchange=${String.format("%.2f%%", change)}")

            emit(TickerUpdate(symbol, currentPrice, change, dailyOpen))
            delay(500) // 增加频率以测试性能，配合 conflate 使用
        }
    }.conflate().flowOn(Dispatchers.Default)

    /**
     * K 线观察流。
     * 指令 Phase 7.4-Kline-TimeAuthorityFix: 强制时间主权由 Candle 决定，禁止 derived now。
     */
    fun observeKlineBatches(symbol: String, timeframe: String, timeProvider: TimeProvider): Flow<KlineBatch> = flow {
        val timeframeMillis = when (timeframe.lowercase()) {
            "1m" -> 60_000L
            "5m" -> 300_000L
            "15m" -> 900_000L
            "1h" -> 3_600_000L
            "4h" -> 14_400_000L
            "1d" -> 86_400_000L
            else -> 60_000L
        }

        // 红线要求：禁止为不支持的币种生成 K 线
        if (!isKlineSupported(symbol)) {
            Log.e(TAG, "[KLINE][UNSUPPORTED] symbol=$symbol")
            return@flow
        }

        val nowMs = timeProvider.now()

        // 1. Snapshot 构建规则修正 (Phase 7.4 Rule 3)
        // 必须先确定历史栅格，最后一根 Final 决定 Forming。
        val initialGridOpenTime = (nowMs / timeframeMillis) * timeframeMillis
        val snapshotCandles = mutableListOf<Candle>()

        // 往前生成 99 根已收盘的 K 线 (倒推历史)
        var historyOpenTime = initialGridOpenTime - (timeframeMillis * 99)
        repeat(99) {
            val open = getDeterministicPrice(symbol, historyOpenTime, timeframeMillis)
            val close = getDeterministicPrice(symbol, historyOpenTime + timeframeMillis, timeframeMillis)

            var high = maxOf(open, close)
            var low = minOf(open, close)
            val samplingStep = timeframeMillis / 6
            for (i in 1..5) {
                val sampledPrice = getDeterministicPrice(symbol, historyOpenTime + i * samplingStep, timeframeMillis)
                high = maxOf(high, sampledPrice)
                low = minOf(low, sampledPrice)
            }

            snapshotCandles.add(Candle(
                openTime = historyOpenTime,
                closeTime = historyOpenTime + timeframeMillis,
                open = open, high = high, low = low, close = close,
                volume = 1000.0,
                isFinal = true
            ))
            historyOpenTime += timeframeMillis
        }

        // Rule 3: forming.openTime = lastFinal.closeTime
        val lastFinal = snapshotCandles.last()
        val firstPriceNow = getDeterministicPrice(symbol, nowMs)
        var currentCandle = Candle(
            openTime = lastFinal.closeTime,
            closeTime = lastFinal.closeTime + timeframeMillis,
            open = lastFinal.close, // 强制连续性，防止大实体
            high = maxOf(lastFinal.close, firstPriceNow),
            low = minOf(lastFinal.close, firstPriceNow),
            close = firstPriceNow,
            volume = 0.0,
            isFinal = false
        )
        snapshotCandles.add(currentCandle)

        // 发送 Snapshot
        emit(KlineBatch(
            symbol = symbol, timeframe = timeframe,
            candles = snapshotCandles.toList(),
            source = MarketDataSource.OKX_MOCK, isSnapshot = true
        ))

        // 2. 独立行情驱动 Loop (Phase 7.4-C + TimeAuthorityFix)
        while (true) {
            val tickerTime = timeProvider.now()
            val price = getDeterministicPrice(symbol, tickerTime, timeframeMillis)
            val incrementalCandles = mutableListOf<Candle>()

            // Rule 2: 唯一合法的推进规则
            // 使用 candle.closeTime 作为推进阈值，禁止 derivation of openTime from now.
            while (tickerTime >= currentCandle.closeTime) {
                // Finalize current
                val finalized = currentCandle.copy(isFinal = true)
                incrementalCandles.add(finalized)

                // Rule 4: Gap filling / New bar 必须基于 lastFinal.closeTime
                currentCandle = Candle(
                    openTime = finalized.closeTime,
                    closeTime = finalized.closeTime + timeframeMillis,
                    open = finalized.close,
                    high = finalized.close,
                    low = finalized.close,
                    close = finalized.close,
                    volume = 0.0,
                    isFinal = false
                )
            }

            // Update forming bar
            currentCandle = currentCandle.copy(
                close = price,
                high = maxOf(currentCandle.high, price),
                low = minOf(currentCandle.low, price)
            )
            incrementalCandles.add(currentCandle)

            // Anchor logic (Phase 7.4-E)
            val anchor = CandleAnchor(
                currentPrice = price,
                priceY = 0f,
                nowMs = tickerTime,
                xRatio = (tickerTime - currentCandle.openTime).toFloat() / timeframeMillis
            )

            emit(KlineBatch(
                symbol = symbol, timeframe = timeframe,
                candles = incrementalCandles,
                source = MarketDataSource.OKX_MOCK, isSnapshot = false,
                anchor = anchor
            ))

            delay(500)
        }
    }.flowOn(Dispatchers.Default)
}
