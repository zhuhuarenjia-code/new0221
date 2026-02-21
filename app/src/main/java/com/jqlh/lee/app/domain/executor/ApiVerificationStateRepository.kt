package com.jqlh.lee.app.domain.executor

import java.util.concurrent.atomic.AtomicReference

/**
 * API 验证状态 (SSOT)
 */
enum class ApiVerificationState {
    VERIFIED,       // 已验证可用
    NOT_VERIFIED,   // 未验证
    INVALID         // 验证失败（凭证错误）
}

/**
 * API 验证结果记录。
 * 绑定了验证状态及其对应的凭证指纹。
 */
data class ApiVerificationRecord(
    val state: ApiVerificationState,
    val fingerprint: String? = null
)

/**
 * API 验证状态仓库接口 (Single Source of Truth)
 */
interface ApiVerificationStateRepository {
    fun getRecord(): ApiVerificationRecord
    fun setRecord(record: ApiVerificationRecord)

    // 向后兼容方法
    fun getState(): ApiVerificationState = getRecord().state
    fun setState(state: ApiVerificationState) {
        setRecord(ApiVerificationRecord(state))
    }
}

/**
 * 默认实现 (使用 AtomicReference 确保线程安全)
 */
class DefaultApiVerificationStateRepository : ApiVerificationStateRepository {
    private val record = AtomicReference(ApiVerificationRecord(ApiVerificationState.NOT_VERIFIED))

    override fun getRecord(): ApiVerificationRecord = record.get()

    override fun setRecord(record: ApiVerificationRecord) {
        this.record.set(record)
    }
}
