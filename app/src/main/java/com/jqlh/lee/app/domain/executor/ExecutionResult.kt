package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.license.LicenseStatus
import java.util.UUID

/**
 * 交易执行结果的结构化表示。
 */
sealed class ExecutionResult {
    /**
     * 执行被允许。
     * @property locks 经过的所有安全锁说明。
     */
    data class Allowed(val locks: String) : ExecutionResult()

    /**
     * 执行被拒绝。
     * @property reason 拒绝的具体原因（技术层面）。
     * @property userFacingReason 用户可理解的拒绝说明。
     */
    data class Denied(
        val technicalReason: String,
        val reason: UserFacingReason = UserFacingReason.Unknown
    ) : ExecutionResult()

    /**
     * 执行失败（异常或错误）。
     * @property message 错误信息。
     * @property reason 用户可理解的描述。
     */
    data class Failed(
        val message: String,
        val reason: UserFacingReason = UserFacingReason.Unknown
    ) : ExecutionResult()

    /**
     * 需要人工确认。
     * @property signal 需要确认的信号。
     * @property attemptId 当前执行尝试的唯一ID。
     */
    data class NeedHumanConfirmation(
        val signal: com.jqlh.lee.app.domain.model.TradeSignal,
        val attemptId: java.util.UUID
    ) : ExecutionResult()
}

/**
 * 闸口状态快照。
 * 用于确保同一个 ExecutionAttempt 内的判定一致性（单调性）。
 * 指令 28-最终设计：冻结 API 和 License 状态，防止 iteration 过程中路径改变。
 * 指令 6.1-b: 强制冻结机制与 SSOT 决策源。
 */
data class GateSnapshot(
    val id: UUID? = null, // SnapshotId
    val apiState: ApiVerificationState,
    val licenseStatus: LicenseStatus,
    val requiresHumanConfirmation: Boolean = true,
    val apiFingerprint: String? = null,

    // 指令 5.4.2: 持久化闸口判定结果，用于 REPLAY 复用
    val licenseResult: GateResult = GateResult.PENDING,
    val riskResult: GateResult = GateResult.PENDING,
    val confirmationResult: GateResult = GateResult.PENDING,

    // 指令 6.1-b: 核心决策与架构不变式
    // 指令 6.1-c: 语义澄清，使用 gateDecision
    val gateDecision: GateResult = GateResult.PENDING,
    val deterministic: Boolean = true,
    val frozen: Boolean = true,

    // 指令 6.3-B1: 明确状态与来源
    val status: SnapshotStatus = SnapshotStatus.NOT_FROZEN,
    val source: SnapshotSource = SnapshotSource.REALTIME,

    // 指令 S7-03: 强绑定时间来源
    val timeSourceType: SnapshotSource = SnapshotSource.REALTIME,

    // 指令 S7-03: 强制时间来源冻结
    val timestamp: Long = 0L,

    // 指令 S7-04: 信号来源追踪
    val signalSource: SignalSourceSnapshot? = null,

    // Phase 7.2: 用户级判定说明
    val reason: UserFacingReason = UserFacingReason.Unknown
) {
    /**
     * 将当前快照冻结为事实记录。
     */
    fun freeze(
        decision: GateResult,
        isDeterministic: Boolean = true,
        source: SnapshotSource = SnapshotSource.SNAPSHOT,
        timeSourceType: SnapshotSource = SnapshotSource.SNAPSHOT,
        frozenAt: Long = 0L,
        reason: UserFacingReason = UserFacingReason.Unknown
    ): GateSnapshot {
        return this.copy(
            id = UUID.randomUUID(),
            gateDecision = decision,
            deterministic = isDeterministic,
            frozen = true,
            status = SnapshotStatus.FROZEN,
            source = source,
            timeSourceType = timeSourceType,
            timestamp = frozenAt, // 冻结时的确切时间
            reason = reason
        )
    }

    /**
     * 生成只读摘要。
     * 指令 3.1.1：用于 ExecutionRecord。
     */
    fun summary(): String {
        return "SnapshotId=${id ?: "NONE"}, API=${apiState}, License=${licenseStatus}, Results(L=$licenseResult, R=$riskResult, C=$confirmationResult), Gate=$gateDecision, Frozen=$frozen"
    }

    companion object {
        /**
         * 创建一个允许所有操作的快照，通常用于回测或无需卫兵校验的内部场景。
         */
        fun allPass() = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = false,
            frozen = false
        )
    }
}
