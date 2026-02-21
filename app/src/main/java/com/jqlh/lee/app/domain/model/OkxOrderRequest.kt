package com.jqlh.lee.app.domain.model

/**
 * 代表一个发送给 OKX 的下单请求的本地数据结构。
 *
 * 这个数据类仅用于将内部的 `StrategyEvent` 映射为特定于交易所的参数，
 * 以便进行日志记录和未来的实盘对接。它本身不包含任何业务逻辑。
 *
 * @property instId 产品ID，例如 "BTC-USDT"。
 * @property tdMode 交易模式，例如 "cross"（全仓）。
 * @property side 订单方向，"buy" 或 "sell"。
 * @property ordType 订单类型，例如 "market"（市价单）。
 * @property sz 委托数量。
 */
data class OkxOrderRequest(
    val instId: String,
    val tdMode: String,
    val side: String,
    val ordType: String,
    val sz: String
)
