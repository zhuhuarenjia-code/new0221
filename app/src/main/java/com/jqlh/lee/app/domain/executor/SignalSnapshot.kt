package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.model.StrategySignal
import java.util.UUID

/**
 * 交易信号快照。
 * 指令 3.3.1：用于实现 Signal Replay。
 * 指令 纠偏：使用纯 JVM 友好的序列化方式，避免单元测试中的 Android Stub 干扰。
 */
data class SignalSnapshot(
    val id: UUID = UUID.randomUUID(),
    val signalHash: String,
    val signalPayload: String, // 序列化后的字符串
    val schemaVersion: Int = 1,
    val createdAt: Long
) {
    companion object {
        fun fromTradeSignal(
            signal: TradeSignal,
            timeProvider: com.jqlh.lee.app.domain.util.TimeProvider = com.jqlh.lee.app.domain.util.SystemTimeProvider()
        ): SignalSnapshot {
            // 使用简单的 管道分隔符 序列化
            val payload = listOf(
                "symbol=${signal.symbol}",
                "side=${signal.side.name}",
                "size=${signal.size}",
                "leverage=${signal.leverage ?: "null"}"
            ).joinToString("|")

            return SignalSnapshot(
                signalHash = signal.hash(),
                signalPayload = payload,
                createdAt = timeProvider.now()
            )
        }
    }

    /**
     * 将快照还原为 TradeSignal。
     */
    fun toTradeSignal(): TradeSignal {
        val map = signalPayload.split("|").associate {
            val parts = it.split("=", limit = 2)
            parts[0] to parts[1]
        }

        return TradeSignal(
            symbol = map["symbol"] ?: "",
            side = StrategySignal.valueOf(map["side"] ?: "HOLD"),
            size = map["size"] ?: "0",
            leverage = map["leverage"]?.let { if (it == "null") null else it.toInt() }
        )
    }
}
