package com.jqlh.lee.app.core.strategy

import com.jqlh.lee.app.core.model.SignalType
import java.math.BigDecimal

data class StrategySignal(
    val type: SignalType,
    val reason: String,
    val stopLoss: BigDecimal? = null,
    val takeProfit: BigDecimal? = null
)
