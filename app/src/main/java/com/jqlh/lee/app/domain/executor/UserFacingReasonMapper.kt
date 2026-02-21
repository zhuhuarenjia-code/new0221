package com.jqlh.lee.app.domain.executor

/**
 * 用户级判定说明映射器。
 * 指令 7.2-final: 将所有的技术执行结局转换为结构化的 UserFacingReason。
 */
object UserFacingReasonMapper {

    /**
     * 根据执行结局映射 Reason。
     */
    fun fromOutcome(outcome: ExecutionOutcome, role: AttemptRole): UserFacingReason {
        return when (outcome) {
            ExecutionOutcome.ALLOWED -> UserFacingReason.Success
            ExecutionOutcome.WAITING_CONFIRMATION -> UserFacingReason.WaitingConfirmation
            ExecutionOutcome.BLOCKED -> UserFacingReason.DeniedHard
            ExecutionOutcome.BLOCKED_SOFT -> UserFacingReason.DeniedRisk
            ExecutionOutcome.FAILED_EXECUTION -> UserFacingReason.Unknown
            ExecutionOutcome.STRATEGY_STOPPED -> UserFacingReason.Success
        }
    }

    /**
     * 根据 BlockedReason 映射更细致的 Reason。
     */
    fun fromBlockedReason(blockedReason: BlockedReason?, technicalMessage: String? = null): UserFacingReason {
        if (blockedReason != null && blockedReason != BlockedReason.NONE) {
            return when (blockedReason) {
                BlockedReason.API_NOT_VERIFIED,
                BlockedReason.LICENSE_EXPIRED -> UserFacingReason.DeniedHard
                BlockedReason.RISK_DENIED -> UserFacingReason.DeniedRisk
                BlockedReason.SAFETY_DENIED -> UserFacingReason.DeniedHard
                BlockedReason.REPLAY_NOT_DETERMINISTIC -> UserFacingReason.ReplayNotAllowed // 策略层面回放受限
                BlockedReason.REPLAY_SNAPSHOT_MISSING -> UserFacingReason.ReplayNotAllowed
                BlockedReason.REPLAY_ORIGINAL_GATE_NOT_PASSED -> UserFacingReason.ReplayNotAllowed
                else -> UserFacingReason.Unknown
            }
        }

        // 处理技术性错误消息映射
        return when {
            technicalMessage?.contains("Non-deterministic time source") == true -> UserFacingReason.EnvRestricted
            technicalMessage?.contains("Time source mismatch") == true -> UserFacingReason.Unknown
            technicalMessage?.contains("requires frozen snapshot") == true -> UserFacingReason.ReplayNotAllowed
            else -> UserFacingReason.Unknown
        }
    }

    /**
     * 获取 Replay 操作前的建议状态。
     */
    fun getReplayStatus(status: ExecutionStatus, snapshotId: java.util.UUID?): UserFacingReason {
        return if (status == ExecutionStatus.EXECUTED && snapshotId != null) {
            UserFacingReason.ReplayReady
        } else {
            UserFacingReason.ReplayNotAllowed
        }
    }
}

/**
 * 闸口状态翻译（保留用于旧日志或非 Reason 场景）。
 */
object GateAuditTranslator {
    fun translateResult(result: GateResult): String = when (result) {
        GateResult.ALLOW -> "允许执行 (ALLOW)"
        GateResult.DENY -> "拦截拒绝 (DENY)"
        GateResult.SKIP -> "已跳过 (SKIP)"
        GateResult.PENDING -> "等待判定 (PENDING)"
    }

    fun translateSource(source: SnapshotSource): String = when (source) {
        SnapshotSource.REALTIME -> "实时采集 (REALTIME)"
        SnapshotSource.SNAPSHOT -> "回溯记录 (SNAPSHOT)"
    }

    fun translateOutcome(outcome: ExecutionOutcome): String = when (outcome) {
        ExecutionOutcome.ALLOWED -> "执行成功"
        ExecutionOutcome.BLOCKED -> "硬性拦截"
        ExecutionOutcome.BLOCKED_SOFT -> "风控拦截"
        ExecutionOutcome.WAITING_CONFIRMATION -> "等待确认"
        ExecutionOutcome.FAILED_EXECUTION -> "执行异常"
        ExecutionOutcome.STRATEGY_STOPPED -> "策略停止"
    }

    fun translateAttemptType(type: AttemptType): String = when (type) {
        AttemptType.USER -> "用户发起"
        AttemptType.REPLAY -> "审计回放"
        AttemptType.CONFIRM_CONTINUE -> "人工核准后执行"
        AttemptType.BACKTEST -> "策略回测"
    }

    fun translateHumanStatus(status: HumanConfirmationStatus): String = when (status) {
        HumanConfirmationStatus.REQUIRED -> "等待核准"
        HumanConfirmationStatus.CONSUMED -> "核准通过"
        HumanConfirmationStatus.SKIPPED -> "无需核准 (自动通过)"
    }
}
