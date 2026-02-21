package com.jqlh.lee.app.domain.executor

import java.util.UUID

/**
 * 人工确认令牌 (Single-Use Token)
 * Phase 7.4-PostFix: 使用 Long (epochMillis).
 */
data class HumanConfirmationToken(
    val id: UUID,
    val attemptId: UUID, // 绑定执行尝试
    val signalHash: String,
    val strategyId: String,
    val strategyVersion: Int,
    val strategyFingerprint: String,
    val confirmedAt: Long,
    val expiresAt: Long,
    val consumed: Boolean = false
)
