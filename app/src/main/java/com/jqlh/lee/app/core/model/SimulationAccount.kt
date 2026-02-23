package com.jqlh.lee.app.core.model

import java.math.BigDecimal

data class SimulationAccount(
    val balance: BigDecimal,
    val marginUsed: BigDecimal,
    val openPositions: List<Position>,
    val tradeHistory: List<Trade>
)
