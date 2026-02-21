package com.jqlh.lee.app.domain.strategy

import java.security.MessageDigest

/**
 * 策略指纹计算器。
 * 指令 4.1.3：使用 canonical JSON + SHA256。
 * 指令 纠偏：不依赖 Android JSONObject 以适配单元测试。
 */
object StrategyFingerprintCalculator {

    /**
     * 计算策略定义的指纹。
     * 排除 createdAt 以保证相同参数和 ID 的指纹一致。
     */
    fun calculate(strategyId: String, version: Int, params: StrategyParams): String {
        // 实现简单的 Canonical JSON 风格序列化
        val paramsMap = params.toCanonicalMap().toSortedMap()
        val paramsString = paramsMap.entries.joinToString(",") { "${it.key}=${it.value}" }

        val canonicalString = "strategyId=$strategyId,version=$version,params={$paramsString}"
        return sha256(canonicalString)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
