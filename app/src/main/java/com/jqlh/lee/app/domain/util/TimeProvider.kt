package com.jqlh.lee.app.domain.util

import com.jqlh.lee.app.domain.executor.SnapshotSource

/**
 * 时间供应器接口。
 * 指令 S7-03: 强制时间不变式。
 * Phase 7.4-PostFix: 统一使用 Long (epochMillis) 以支持 API 24.
 */
interface TimeProvider {
    val sourceType: SnapshotSource
    fun now(): Long
}

/**
 * 系统时间供应器（用于 REAL / PAPER 模式）。
 */
class SystemTimeProvider : TimeProvider {
    override val sourceType: SnapshotSource = SnapshotSource.REALTIME
    override fun now(): Long = System.currentTimeMillis()
}

/**
 * 确定性时间供应器（用于 REPLAY / BACKTEST 模式）。
 * 时间只能由外部注入。
 */
class DeterministicTimeProvider(private var fixedTime: Long) : TimeProvider {
    override val sourceType: SnapshotSource = SnapshotSource.SNAPSHOT
    override fun now(): Long = fixedTime

    fun setTime(newTime: Long) {
        fixedTime = newTime
    }

    companion object {
        fun from(snapshot: com.jqlh.lee.app.domain.executor.GateSnapshot): DeterministicTimeProvider {
            return DeterministicTimeProvider(snapshot.timestamp)
        }
    }
}
