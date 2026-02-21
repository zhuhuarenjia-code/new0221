package com.jqlh.lee.app.domain.model

/**
 * 将策略层输出的信号转换为执行层通用的交易信号。
 * 职责：解耦策略逻辑与具体订单参数。
 */
fun StrategySignal.toTradeSignal(
    symbol: String,
    size: String,
    leverage: Int? = null
): TradeSignal {
    return TradeSignal(
        symbol = symbol,
        side = this,
        size = size,
        leverage = leverage
    )
}
