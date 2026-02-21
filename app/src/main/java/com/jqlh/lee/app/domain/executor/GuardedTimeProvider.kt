package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.util.TimeProvider

/**
 * 受保护的时间供应器。
 * 指令 S7-03: 强制时间不变式。
 * 在 REPLAY / BACKTEST 模式下强制使用快照时间，否则使用系统时间。
 * Phase 7.4-PostFix: 统一使用 Long (epochMillis).
 */
class GuardedTimeProvider(
    private val systemTimeProvider: TimeProvider,
    private var role: AttemptRole = AttemptRole.USER,
    private var snapshotTime: Long? = null
) : TimeProvider {

    override val sourceType: SnapshotSource
        get() = if (role == AttemptRole.REPLAY || role == AttemptRole.BACKTEST) {
            SnapshotSource.SNAPSHOT
        } else {
            SnapshotSource.REALTIME
        }

    fun updateContext(newRole: AttemptRole, newSnapshotTime: Long?) {
        this.role = newRole
        this.snapshotTime = newSnapshotTime
    }

    override fun now(): Long {
        return if (role == AttemptRole.REPLAY || role == AttemptRole.BACKTEST) {
            snapshotTime ?: error("ILLEGAL_STATE: Snapshot time missing in audit mode (S7-03 Violation)")
        } else {
            systemTimeProvider.now()
        }
    }
}
