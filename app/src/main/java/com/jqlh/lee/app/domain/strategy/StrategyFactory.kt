package com.jqlh.lee.app.domain.strategy

import android.util.Log

/**
 * 策略工厂。
 * 指令 4.1.2：管理版本单调递增和策略定义创建。
 */
object StrategyFactory {

    /**
     * 创建新的策略定义。
     */
    fun createNew(
        strategyId: String,
        previousDefinition: StrategyDefinition?,
        params: StrategyParams,
        isDeterministic: Boolean = false,
        createdAt: Long = 0L
    ): StrategyDefinition {
        val currentFingerprint = StrategyFingerprintCalculator.calculate(
            strategyId = strategyId,
            version = previousDefinition?.version ?: 1,
            params = params
        )

        if (previousDefinition != null) {
            // 如果指纹一致，说明参数没变，返回原定义
            if (previousDefinition.fingerprint == currentFingerprint) {
                return previousDefinition
            }
        }

        val newVersion = if (previousDefinition == null) 1 else previousDefinition.version + 1

        val finalFingerprint = StrategyFingerprintCalculator.calculate(
            strategyId = strategyId,
            version = newVersion,
            params = params
        )

        val definition = StrategyDefinition(
            strategyId = strategyId,
            version = newVersion,
            params = params,
            createdAt = createdAt,
            fingerprint = finalFingerprint,
            isDeterministic = isDeterministic
        )

        // 指令 4.1.7：结构化日志
        Log.i("StrategyVersioning", "[STRATEGY] strategyId=${definition.strategyId}, version=${definition.version}, fingerprint=${definition.fingerprint}, params=${params.toCanonicalMap()}")

        return definition
    }
}
