package com.jqlh.lee.app.domain.model

/**
 * 账户资金快照。
 * 指令 7.3-D: UI 资金来源。
 */
data class AccountSnapshot(
    val availableBalance: String,
    val totalEquity: String,
    val currency: String = "USDT",
    val timestamp: Long
)
