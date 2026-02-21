package com.jqlh.lee.app.domain.executor

import android.util.Log
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

/**
 * 人工确认存储接口 (SSOT)
 */
interface HumanConfirmationStore {
    fun current(): HumanConfirmationToken?
    fun save(token: HumanConfirmationToken)
    fun put(
        signalHash: String,
        attemptId: UUID,
        strategyId: String,
        strategyVersion: Int,
        strategyFingerprint: String,
        ttlMillis: Long,
        timeProvider: com.jqlh.lee.app.domain.util.TimeProvider = com.jqlh.lee.app.domain.util.SystemTimeProvider()
    ): UUID
    fun consume(tokenId: UUID, attemptId: UUID): Boolean
    fun clear()
}

/**
 * 默认实现，确保金融级单次消费原子性。
 */
class DefaultHumanConfirmationStore : HumanConfirmationStore {
    private val TAG = "HumanConfirmationStore"
    private val tokenRef = AtomicReference<HumanConfirmationToken?>(null)

    override fun current(): HumanConfirmationToken? = tokenRef.get()

    override fun save(token: HumanConfirmationToken) {
        tokenRef.set(token)
        Log.i(TAG, "[HUMAN CONFIRMATION] created tokenId=${token.id}, attemptId=${token.attemptId}")
    }

    override fun put(
        signalHash: String,
        attemptId: UUID,
        strategyId: String,
        strategyVersion: Int,
        strategyFingerprint: String,
        ttlMillis: Long,
        timeProvider: com.jqlh.lee.app.domain.util.TimeProvider
    ): UUID {
        val now = timeProvider.now()
        val token = HumanConfirmationToken(
            id = UUID.randomUUID(),
            attemptId = attemptId,
            signalHash = signalHash,
            strategyId = strategyId,
            strategyVersion = strategyVersion,
            strategyFingerprint = strategyFingerprint,
            confirmedAt = now,
            expiresAt = now + ttlMillis
        )
        save(token)
        return token.id
    }

    override fun clear() {
        val old = tokenRef.getAndSet(null)
        if (old != null) {
            Log.i(TAG, "[HUMAN CONFIRMATION] store cleared. Removed tokenId=${old.id}, attemptId=${old.attemptId}")
        }
    }

    override fun consume(tokenId: UUID, attemptId: UUID): Boolean {
        val current = tokenRef.get()

        // 校验 tokenId, consumed 状态, 以及 attemptId 绑定
        if (current == null || current.id != tokenId || current.consumed || current.attemptId != attemptId) {
            Log.w(TAG, "[HUMAN CONFIRMATION] consume failed: missing, already used, or attemptId mismatch")
            return false
        }

        // 标记为已消费并写回
        val consumedToken = current.copy(consumed = true)
        if (tokenRef.compareAndSet(current, consumedToken)) {
            Log.i(TAG, "[HUMAN CONFIRMATION] consumed tokenId=${tokenId}, attemptId=${attemptId}")
            return true
        }

        Log.w(TAG, "[HUMAN CONFIRMATION] consume failed: concurrent modification")
        return false
    }
}
