package com.jqlh.lee.app.domain.model

/**
 * 代表一个模拟盘持仓。
 *
 * 这是一个最小化的状态表示，仅包含用于模拟交易逻辑的核心字段。
 *
 * @property side 持仓方向 (多头或空头)。
 * @property entryPrice 建仓价格。
 * @property quantity 持仓数量。
 * @property entryTimestamp 建仓时的时间戳。
 */
data class PaperPosition(
    val side: PositionSide,
    val entryPrice: Double,
    val quantity: Double,
    val entryTimestamp: Long
)
