package com.jqlh.lee.app.domain.executor

/**
 * 最终交易安全闸口 (FinalTradeSafetyGate)
 *
 * 职责：作为实盘交易链条中最后一个不可绕过的裁决点。
 * 约束：只允许根据上下文返回 ALLOW/DENY，严禁包含网络请求或状态修改逻辑。
 */
interface FinalTradeSafetyGate {
    /**
     * 执行最终安全裁决。
     *
     * @param context 包含交易意图的不可变上下文。
     * @return 裁决结果 ALLOW (允许) 或 DENY (拒绝)。
     */
    fun check(context: TradeContext): GateDecision
}

/**
 * 裁决判定结果
 */
enum class GateDecision {
    ALLOW, DENY
}

/**
 * 交易上下文，由 GuardedTradeExecutor 构造。
 * 严禁包含明文 API Key 等敏感信息。
 */
data class TradeContext(
    val isExecutable: Boolean,
    val timestamp: Long,
    val isSimulation: Boolean = true
)
