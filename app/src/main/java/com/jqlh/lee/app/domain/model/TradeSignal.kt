package com.jqlh.lee.app.domain.model

/**
 * 交易信号数据类 (TradeSignal)
 * 职责：封装具体交易参数，作为执行和确认的稳定指纹。
 */
data class TradeSignal(
    val symbol: String,
    val side: StrategySignal,
    val size: String,
    val leverage: Int?
) {
    /**
     * 生成稳定指纹，用于确认绑定。
     * 仅包含影响下单语义的字段。
     */
    fun hash(): String {
        return listOf(
            side.name,
            symbol,
            size,
            leverage?.toString() ?: "NA"
        ).joinToString("|")
    }
}
