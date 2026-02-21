package com.jqlh.lee.app.domain.executor

/**
 * 尝试角色。
 * 指令 5.2.1：统一执行、确认和重放语义。
 */
enum class AttemptRole {
    /**
     * 用户原始执行尝试。
     */
    USER,

    /**
     * 确认后的延续执行尝试。
     */
    CONFIRM_CONTINUE,

    /**
     * 重放/审计尝试。
     */
    REPLAY,

    /**
     * 策略回测尝试。
     */
    BACKTEST;

    /**
     * 指令 5.4.2: 角色是否需要人工确认逻辑（创建/消费令牌）。
     */
    fun requiresHumanConfirmation(): Boolean {
        return this == USER || this == CONFIRM_CONTINUE
    }
}
