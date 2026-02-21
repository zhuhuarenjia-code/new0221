package com.jqlh.lee.app.domain.model

/**
 * 策略输出信号，定义了所有策略可能产生的交易指令。
 */
enum class StrategySignal {
    /**
     * 开多仓
     */
    LONG,

    /**
     * 开空仓
     */
    SHORT,

    /**
     * 平仓（无论是多仓还是空仓）
     */
    CLOSE,

    /**
     * 保持现有仓位，不进行任何操作
     */
    HOLD
}
