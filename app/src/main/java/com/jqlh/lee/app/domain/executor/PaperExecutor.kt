package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.PaperPosition
import com.jqlh.lee.app.domain.model.PositionSide
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal

import com.jqlh.lee.app.domain.util.SystemTimeProvider
import com.jqlh.lee.app.domain.util.TimeProvider

/**
 * 一个有状态的、用于模拟盘交易的 `TradeExecutor` 实现。
 */
class PaperExecutor(
    private val timeProvider: TimeProvider = SystemTimeProvider()
) : TradeExecutor {

    private var currentPosition: PaperPosition? = null

    fun getCurrentPosition(): PaperPosition? {
        return currentPosition
    }

    override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        val signal = attempt.signal
        when (signal.side) {
            StrategySignal.LONG -> {
                if (currentPosition == null) {
                    currentPosition = PaperPosition(
                        side = PositionSide.LONG,
                        entryPrice = 100.0,
                        quantity = 1.0,
                        entryTimestamp = timeProvider.now()
                    )
                }
            }
            StrategySignal.SHORT -> {
                if (currentPosition == null) {
                    currentPosition = PaperPosition(
                        side = PositionSide.SHORT,
                        entryPrice = 100.0,
                        quantity = 1.0,
                        entryTimestamp = timeProvider.now()
                    )
                }
            }
            StrategySignal.CLOSE -> {
                if (currentPosition != null) {
                    currentPosition = null
                }
            }
            StrategySignal.HOLD -> {
                // Do nothing
            }
        }
        return ExecutionResult.Allowed("Paper")
    }

    override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        return execute(attempt, role)
    }
}
