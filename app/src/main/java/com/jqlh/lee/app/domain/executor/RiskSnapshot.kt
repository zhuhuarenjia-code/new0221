package com.jqlh.lee.app.domain.executor

import java.util.UUID

/**
 * 风险快照（不可变）。
 * 指令 5.1.1：在尝试创建时冻结风险限额。
 */
data class RiskSnapshot(
    val id: UUID = UUID.randomUUID(),
    val maxOrderSize: Double,
    val maxNotional: Double,
    val maxOpenPositions: Int,
    val strategyRiskCap: Double,

    // 为了满足确定性重放（5.1.4），必须记录检查时的实时指标
    val currentOpenPositions: Int,
    val currentStrategyNotional: Double,

    // 指令 5.3：缓存原始决策结果以验证确定性
    val originalStatus: DecisionResult = DecisionResult.Undecided
)
