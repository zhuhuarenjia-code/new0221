package com.jqlh.lee.app.domain.executor

import java.util.UUID

/**
 * 尝试上下文。
 * 指令 5.3.1：统一 Gate 访问的血缘语义。
 */
data class AttemptContext(
    val attemptId: UUID,
    val role: AttemptRole,
    val originalAttemptId: UUID?,
    val parentAttemptId: UUID?,
    val mode: TradeExecutionMode
) {
    companion object {
        fun fromAttempt(attempt: ExecutionAttempt): AttemptContext {
            return AttemptContext(
                attemptId = attempt.id,
                role = attempt.role,
                originalAttemptId = attempt.originalAttemptId,
                parentAttemptId = attempt.parentAttemptId,
                mode = attempt.executionMode
            )
        }
    }
}
