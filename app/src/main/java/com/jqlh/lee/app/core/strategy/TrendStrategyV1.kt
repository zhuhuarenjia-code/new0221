package com.jqlh.lee.app.core.strategy

import com.jqlh.lee.app.core.model.Direction
import com.jqlh.lee.app.core.model.Kline
import com.jqlh.lee.app.core.model.Position
import com.jqlh.lee.app.core.model.SignalType
import java.math.BigDecimal
import java.math.RoundingMode

class TrendStrategyV1(val period: Int = 20) : Strategy {
    private var currentPosition: Position? = null
    private var prevEma: BigDecimal? = null
    private var currentEma: BigDecimal? = null
    private var prevClose: BigDecimal? = null
    private var currentClose: BigDecimal? = null

    private val alpha: BigDecimal = BigDecimal.valueOf(2)
        .divide(BigDecimal(period + 1), 10, RoundingMode.HALF_UP)

    override fun onNewKline(kline: Kline) {
        if (!kline.isClosed) return

        prevClose = currentClose
        currentClose = kline.close

        prevEma = currentEma
        currentEma = if (currentEma == null) {
            kline.close
        } else {
            // EMA = Price * alpha + prevEma * (1 - alpha)
            kline.close.multiply(alpha)
                .add(currentEma!!.multiply(BigDecimal.ONE.subtract(alpha)))
                .setScale(10, RoundingMode.HALF_UP)
        }
    }

    override fun onPositionUpdate(position: Position?) {
        currentPosition = position
    }

    override fun getSignal(): StrategySignal? {
        val close = currentClose ?: return null
        val ema = currentEma ?: return null
        val pClose = prevClose ?: return null
        val pEma = prevEma ?: return null

        val isCrossAbove = pClose <= pEma && close > ema
        val isCrossBelow = pClose >= pEma && close < ema

        return when {
            isCrossAbove -> {
                when (currentPosition?.direction) {
                    Direction.SHORT -> StrategySignal(SignalType.CLOSE, "Cross above EMA (Close Short)")
                    null -> StrategySignal(SignalType.OPEN_LONG, "Cross above EMA (Open Long)")
                    else -> StrategySignal(SignalType.NONE, "Already Long")
                }
            }
            isCrossBelow -> {
                when (currentPosition?.direction) {
                    Direction.LONG -> StrategySignal(SignalType.CLOSE, "Cross below EMA (Close Long)")
                    null -> StrategySignal(SignalType.OPEN_SHORT, "Cross below EMA (Open Short)")
                    else -> StrategySignal(SignalType.NONE, "Already Short")
                }
            }
            else -> StrategySignal(SignalType.NONE, "No cross")
        }
    }
}
