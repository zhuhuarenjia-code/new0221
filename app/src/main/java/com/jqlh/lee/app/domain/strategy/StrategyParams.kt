package com.jqlh.lee.app.domain.strategy

/**
 * 策略参数的抽象接口。
 * 指令 4.1：用于实现策略参数的通用化和版本指纹计算。
 */
interface StrategyParams {
    /**
     * 将参数转换为有序的 Map，以便进行 Canonical JSON 序列化。
     */
    fun toCanonicalMap(): Map<String, Any>
}
