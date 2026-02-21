package com.jqlh.lee.app.domain.executor

import android.util.Log
import com.jqlh.lee.app.domain.model.TradeSignal

/**
 * 风险评估结果。
 */
sealed class RiskDecision {
    object PASS : RiskDecision()
    data class DENY(val reason: String) : RiskDecision()
}

/**
 * 风险闸口评估器。
 * 指令 5.1.2：基于 RiskSnapshot 评估交易信号。
 */
object RiskGateEvaluator {

    private const val TAG = "RiskGateEvaluator"

    fun evaluate(
        signal: TradeSignal,
        snapshot: RiskSnapshot,
        gateSnapshot: GateSnapshot? = null,
        shouldLog: Boolean = true
    ): RiskDecision {
        // 指令 6.1-b.1: 强制架构不变式校验
        if (gateSnapshot?.id != null || gateSnapshot?.frozen == true) {
            error("ILLEGAL_STATE: RiskGateEvaluator invoked after GateSnapshot frozen. SnapshotId=${gateSnapshot?.id}")
        }

        val orderSize = signal.size.toDoubleOrNull() ?: 0.0

        val decision = performEvaluation(orderSize, snapshot)

        if (shouldLog) {
            // 指令 5.1.V2: 风险关卡日志记录要求
            val decisionStr = if (decision is RiskDecision.PASS) "PASS" else "DENY"
            val reason = (decision as? RiskDecision.DENY)?.reason ?: ""
            Log.i(TAG, "[RISK EVALUATION] snapshotId=${snapshot.id}, decision=$decisionStr, reason=$reason")
        }

        return decision
    }

    private fun performEvaluation(orderSize: Double, snapshot: RiskSnapshot): RiskDecision {
        // 1. 检查单笔下单数量
        if (orderSize > snapshot.maxOrderSize) {
            return RiskDecision.DENY("Order size $orderSize exceeds limit ${snapshot.maxOrderSize}")
        }

        // 2. 检查持仓数量限制
        if (snapshot.currentOpenPositions >= snapshot.maxOpenPositions) {
            return RiskDecision.DENY("Open positions ${snapshot.currentOpenPositions} reached limit ${snapshot.maxOpenPositions}")
        }

        // 3. 检查策略风险限额 (Strategy Risk Cap)
        // 假设当前下单名义价值近似为 orderSize * 100 (简单模拟)
        val estimatedNotional = orderSize * 100
        if (snapshot.currentStrategyNotional + estimatedNotional > snapshot.strategyRiskCap) {
            return RiskDecision.DENY("Strategy notional would exceed risk cap ${snapshot.strategyRiskCap}")
        }

        return RiskDecision.PASS
    }
}
