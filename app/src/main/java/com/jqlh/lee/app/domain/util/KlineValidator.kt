package com.jqlh.lee.app.domain.util

import com.jqlh.lee.app.domain.model.Candle
import java.util.concurrent.TimeUnit

/**
 * 提供了用于校验 K 线数据的统一工具函数。
 *
 * 设计约束：
 * - 不依赖 Android SDK。
 * - 不依赖协程或 Flow。
 * - 不维护任何内部状态。
 * - 所有函数都必须是纯函数（相同输入 -> 相同输出）。
 */
object KlineValidator {

    /**
     * 判断一根 K 线是否已经闭合，从而决定是否可以将其纳入策略计算。
     * 这是系统中【唯一】的 K 线闭合判断标准。
     *
     * @param candle 要判断的当前 K 线。
     * @param serverTime 当前的服务器时间（毫秒），作为判断的基准。
     * @return 如果 K 线已闭合，则返回 true；否则返回 false。
     */
    fun isKlineClosed(candle: Candle, serverTime: Long): Boolean {
        // Phase 7.4: 严格基于生命周期状态。
        // Strategy / Indicator 禁止使用 isFinal=false 的 bar。
        return candle.isFinal
    }

    /**
     * 将 K 线周期字符串（如 "1m", "4H"）解析为其对应的毫秒数。
     *
     * @param bar 周期字符串。
     * @return 对应的毫秒数。如果周期不受支持，则抛出 IllegalArgumentException。
     */
    private fun barDuration(bar: String): Long {
        return when (bar) {
            "1m" -> TimeUnit.MINUTES.toMillis(1)
            "3m" -> TimeUnit.MINUTES.toMillis(3)
            "5m" -> TimeUnit.MINUTES.toMillis(5)
            "15m" -> TimeUnit.MINUTES.toMillis(15)
            "1H" -> TimeUnit.HOURS.toMillis(1)
            "4H" -> TimeUnit.HOURS.toMillis(4)
            "1D" -> TimeUnit.DAYS.toMillis(1)
            else -> throw IllegalArgumentException("Unsupported bar duration: $bar")
        }
    }
}
