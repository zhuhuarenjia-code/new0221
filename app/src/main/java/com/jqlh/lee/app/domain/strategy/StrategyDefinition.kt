package com.jqlh.lee.app.domain.strategy

/**
 * 不可变策略定义。
 * 指令 4.1.1：确保策略及其参数的版本化和不可变性。
 * Phase 7.4-PostFix: 使用 Long (epochMillis).
 */
data class StrategyDefinition(
    val strategyId: String,
    val version: Int,
    val params: StrategyParams,
    val createdAt: Long,
    val fingerprint: String,
    // 指令 5.4.1: 策略决定论标记
    val isDeterministic: Boolean = false
) {
    // 强制不可变：不提供 copy 方法 (Kotlin data class 会自动生成，但在逻辑上我们不应该使用它来修改 version 等)
    // 这里我们可以通过私有化构造函数或仅暴露接口来进一步限制，但根据指令，我们保持 simple data class
    // 但要在文档中强调不允许 copy 修改以破坏单调性。
}
