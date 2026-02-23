package com.jqlh.lee.app.core.model

import java.math.BigDecimal

data class AccountState(
    val balance: BigDecimal,
    val equity: BigDecimal,
    val marginUsed: BigDecimal,
    val unrealizedPnL: BigDecimal
)
