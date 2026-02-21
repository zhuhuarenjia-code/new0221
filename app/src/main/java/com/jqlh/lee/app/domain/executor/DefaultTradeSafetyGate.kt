package com.jqlh.lee.app.domain.executor

import android.util.Log

/**
 * 安全闸口的默认实现。
 * 遵循“实盘安全定型”原则，目前仅做基础判定。
 */
class DefaultTradeSafetyGate : FinalTradeSafetyGate {
    private val TAG = "FinalTradeSafetyGate"

    override fun check(context: TradeContext): GateDecision {
        // 判定逻辑：完全基于 TradeContext 中的抽象安全语义字段进行判定
        // 禁止直接引用 StrategySignal 或具体策略枚举
        val decision = if (context.isExecutable) {
            GateDecision.ALLOW
        } else {
            GateDecision.DENY
        }

        // 遵循日志要求：Gate 被触发且拦截时，输出结构化日志
        if (decision == GateDecision.DENY) {
            Log.w(TAG, "[FINAL GATE] Trade blocked. Reason=Context is not executable.")
        }

        return decision
    }
}
