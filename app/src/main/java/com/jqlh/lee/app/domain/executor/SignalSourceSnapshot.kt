package com.jqlh.lee.app.domain.executor

import java.util.UUID

/**
 * 信号来源快照。
 * 指令 S7-04: 强制数据（行情）不变式。
 * 记录生成信号时使用的行情数据引用集。
 */
data class SignalSourceSnapshot(
    val signalId: UUID,
    val barIds: List<String>,       // 使用哪些 K 线 ID
    val tickRange: String? = null,  // 如果有 Tick 数据，记录范围
    val dataHash: String,           // hash(barIds + values)
    val marketDataVersion: String   // 行情数据版本
)
