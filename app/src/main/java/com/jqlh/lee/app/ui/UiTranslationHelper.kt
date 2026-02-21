package com.jqlh.lee.app.ui

import android.content.Context
import com.jqlh.lee.app.R
import com.jqlh.lee.app.domain.executor.*

/**
 * UI 层翻译助手，将 Domain 层的技术枚举和 Reason 映射为 Android 资源字符串。
 * 指令 S7.3-07: 跟随系统语言自动切换。
 */
object UiTranslationHelper {

    fun translateReasonTitle(context: Context, reason: UserFacingReason): String {
        val resId = when (reason) {
            UserFacingReason.Success -> R.string.reason_success_title
            UserFacingReason.WaitingConfirmation -> R.string.reason_awaiting_title
            UserFacingReason.DeniedHard -> R.string.reason_hard_deny_title
            UserFacingReason.DeniedRisk -> R.string.reason_risk_deny_title
            UserFacingReason.ReplayNotAllowed -> R.string.reason_replay_no_snapshot_title
            UserFacingReason.ReplayReady -> R.string.reason_replay_ready_title
            UserFacingReason.EnvRestricted -> R.string.reason_env_restricted_title
            UserFacingReason.Unknown -> R.string.reason_unknown_title
            is UserFacingReason.Signal,
            is UserFacingReason.StopLoss,
            is UserFacingReason.TakeProfit,
            is UserFacingReason.Manual -> return reason.displayText
        }
        return context.getString(resId)
    }

    fun translateReasonDescription(context: Context, reason: UserFacingReason): String {
        val resId = when (reason) {
            UserFacingReason.Success -> R.string.reason_success_desc
            UserFacingReason.WaitingConfirmation -> R.string.reason_awaiting_desc
            UserFacingReason.DeniedHard -> R.string.reason_hard_deny_desc
            UserFacingReason.DeniedRisk -> R.string.reason_risk_deny_desc
            UserFacingReason.ReplayNotAllowed -> R.string.reason_replay_no_snapshot_desc
            UserFacingReason.ReplayReady -> R.string.reason_replay_ready_desc
            UserFacingReason.EnvRestricted -> R.string.reason_env_restricted_desc
            UserFacingReason.Unknown -> R.string.reason_unknown_desc
            is UserFacingReason.Signal,
            is UserFacingReason.StopLoss,
            is UserFacingReason.TakeProfit,
            is UserFacingReason.Manual -> return reason.displayText
        }
        return context.getString(resId)
    }

    fun translateReasonSuggestion(context: Context, reason: UserFacingReason): String? {
        val resId = when (reason) {
            UserFacingReason.Success -> R.string.reason_success_hint
            UserFacingReason.WaitingConfirmation -> R.string.reason_awaiting_hint
            UserFacingReason.DeniedHard -> R.string.reason_hard_deny_hint
            UserFacingReason.DeniedRisk -> R.string.reason_risk_deny_hint
            UserFacingReason.ReplayNotAllowed -> R.string.reason_replay_no_snapshot_hint
            UserFacingReason.ReplayReady -> R.string.reason_replay_ready_hint
            UserFacingReason.EnvRestricted -> R.string.reason_env_restricted_hint
            UserFacingReason.Unknown -> R.string.reason_unknown_hint
            is UserFacingReason.Signal,
            is UserFacingReason.StopLoss,
            is UserFacingReason.TakeProfit,
            is UserFacingReason.Manual -> return null
        }
        return context.getString(resId)
    }

    fun translateGateResult(context: Context, result: GateResult): String {
        val resId = when (result) {
            GateResult.ALLOW -> R.string.gate_allow
            GateResult.DENY -> R.string.gate_deny
            GateResult.SKIP -> R.string.gate_skip
            GateResult.PENDING -> R.string.gate_pending
        }
        return context.getString(resId)
    }

    fun translateSnapshotSource(context: Context, source: SnapshotSource): String {
        val resId = when (source) {
            SnapshotSource.REALTIME -> R.string.source_realtime
            SnapshotSource.SNAPSHOT -> R.string.source_snapshot
        }
        return context.getString(resId)
    }

    fun translateOutcome(context: Context, outcome: ExecutionOutcome): String {
        val resId = when (outcome) {
            ExecutionOutcome.ALLOWED -> R.string.outcome_success
            ExecutionOutcome.BLOCKED -> R.string.outcome_hard_block
            ExecutionOutcome.BLOCKED_SOFT -> R.string.outcome_soft_block
            ExecutionOutcome.WAITING_CONFIRMATION -> R.string.outcome_waiting
            ExecutionOutcome.FAILED_EXECUTION -> R.string.outcome_failed
            ExecutionOutcome.STRATEGY_STOPPED -> R.string.outcome_strategy_stopped
        }
        return context.getString(resId)
    }

    fun translateAttemptType(context: Context, type: AttemptType): String {
        val resId = when (type) {
            AttemptType.USER -> R.string.type_user
            AttemptType.REPLAY -> R.string.type_replay
            AttemptType.CONFIRM_CONTINUE -> R.string.type_confirm
            AttemptType.BACKTEST -> R.string.type_backtest
        }
        return context.getString(resId)
    }

    fun translateHumanStatus(context: Context, status: HumanConfirmationStatus): String {
        val resId = when (status) {
            HumanConfirmationStatus.REQUIRED -> R.string.human_required
            HumanConfirmationStatus.CONSUMED -> R.string.human_consumed
            HumanConfirmationStatus.SKIPPED -> R.string.human_skipped
        }
        return context.getString(resId)
    }
}
