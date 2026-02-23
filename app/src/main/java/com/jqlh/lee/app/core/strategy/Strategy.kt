package com.jqlh.lee.app.core.strategy

import com.jqlh.lee.app.core.model.Kline
import com.jqlh.lee.app.core.model.Position

interface Strategy {
    fun onNewKline(kline: Kline)
    fun onPositionUpdate(position: Position?)
    fun getSignal(): StrategySignal?
}
