package com.jqlh.lee.app.domain.engine

/**
 * 仓位状态模型。
 */
data class PositionState(
    val symbol: String,
    val side: String, // LONG / SHORT
    val quantity: Double,
    val entryPrice: Double,
    val entryTime: Long,
    val rootAttemptId: java.util.UUID? = null
)

/**
 * 引擎会话快照。
 * 指令 8.4-1: 引入 EngineSessionSnapshot。
 */
data class EngineSessionSnapshot(
    val lastProcessedCandleTime: Long,
    val accountEquity: Double,
    val openPosition: PositionState?,
    val pendingAttemptId: String?,
    val createdAt: Long
)

/**
 * 引擎运行时状态。
 */
data class EngineRuntimeState(
    val accountEquity: Double,
    val openPosition: PositionState?,
    val processedAttemptIds: Set<String>
)
