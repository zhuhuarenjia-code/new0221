package com.jqlh.lee.app.domain.executor

import android.util.Log
import com.jqlh.lee.app.domain.model.TradeSignal

/**
 * 人工确认闸口 (Human Confirmation Gate)
 * 职责：仅校验当前确认令牌的有效性（只读校验）。
 */
class HumanConfirmationGate(
    private val store: HumanConfirmationStore
) {
    fun check(
        signal: TradeSignal,
        attemptId: java.util.UUID,
        strategyFingerprint: String? = null,
        timeProvider: com.jqlh.lee.app.domain.util.TimeProvider = com.jqlh.lee.app.domain.util.SystemTimeProvider()
    ): ExecutionResult {
        val token = store.current()
            ?: return ExecutionResult.Denied("Missing human confirmation")

        // 指令 4.1：如果提供了 strategyFingerprint，则校验一致性
        if (strategyFingerprint != null && token.strategyFingerprint != strategyFingerprint) {
            Log.w("HumanConfirmationGate", "[SECURITY] Strategy fingerprint mismatch. Token=${token.strategyFingerprint}, Expected=$strategyFingerprint")
            return ExecutionResult.Denied("Strategy fingerprint mismatch")
        }

        // 校验 attemptId 绑定 (防止跨尝试复用)
        if (token.attemptId != attemptId) {
            // 指令 28-安全加固：发现 mismatch 时，如果是新 attempt 或残留，应视为缺失并主动清理
            Log.w("HumanConfirmationGate", "[SECURITY] attemptId mismatch. Found ${token.attemptId}, expected $attemptId. Clearing store.")
            store.clear()
            return ExecutionResult.Denied("Missing human confirmation")
        }

        // 校验是否已消费
        if (token.consumed) {
            Log.w("HumanConfirmationGate", "[SECURITY] Token already consumed.")
            return ExecutionResult.Denied("Human confirmation already consumed")
        }

        // 校验有效期 (30s)
        if (timeProvider.now() > token.expiresAt) {
            Log.w("HumanConfirmationGate", "[SECURITY] Token expired.")
            return ExecutionResult.Denied("Human confirmation expired")
        }

        // 校验信号一致性
        if (token.signalHash != signal.hash()) {
            Log.w("HumanConfirmationGate", "[SECURITY] Signal hash mismatch.")
            return ExecutionResult.Denied("Human confirmation does not match signal")
        }

        return ExecutionResult.Allowed("Human confirmation valid")
    }
}
