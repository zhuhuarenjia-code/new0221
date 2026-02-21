package com.jqlh.lee.app.viewmodel

import com.jqlh.lee.app.domain.model.TradeSignal
import java.util.UUID

/**
 * 交易执行的 UI 状态建模。
 */
sealed class ExecutionUiState {
    /**
     * 空闲状态。
     */
    object Idle : ExecutionUiState()

    /**
     * 正在执行中（Gate 校验或网络请求）。
     */
    data class Executing(val attemptId: UUID? = null) : ExecutionUiState()

    /**
     * 等待人工确认。
     */
    data class AwaitingConfirmation(val signal: TradeSignal, val attemptId: UUID) : ExecutionUiState()

    /**
     * 执行被拒绝（Gate 拦截）。
     * @property reason 拒绝原因（技术描述）。
     * @property userFacingReason 用户可理解的描述。
     */
    data class Denied(
        val technicalReason: String,
        val reason: com.jqlh.lee.app.domain.executor.UserFacingReason,
        val attemptId: UUID? = null
    ) : ExecutionUiState()

    /**
     * 执行失败（网络或系统异常）。
     * @property message 错误信息。
     * @property reason 用户可理解的描述。
     */
    data class Failed(
        val message: String,
        val reason: com.jqlh.lee.app.domain.executor.UserFacingReason,
        val attemptId: UUID? = null
    ) : ExecutionUiState()

    /**
     * 执行成功。
     * @property locks 经过的所有安全锁。
     */
    data class Success(val locks: String, val attemptId: UUID? = null) : ExecutionUiState()
}
