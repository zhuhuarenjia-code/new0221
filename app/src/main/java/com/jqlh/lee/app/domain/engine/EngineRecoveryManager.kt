package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.*
import com.jqlh.lee.app.util.GsonUtils
import java.io.File
import java.util.*

/**
 * ENGINE RECOVERABILITY FROZEN - PHASE 8.4
 * Any change requires replay + recovery regression validation.
 */
open class EngineRecoveryManager(
    private val journalRepository: ExecutionJournalRepository,
    private val historyRepository: ExecutionHistoryRepository,
    private val storageDir: File
) {
    private val gson = GsonUtils.gson
    private val snapshotFile = File(storageDir, "engine_session.json")

    /**
     * 执行恢复流程，重建引擎运行时状态。
     * 指令 8.4-2 & 3: Journal-first Replay.
     */
    fun restore(): EngineRuntimeState {
        // 1. 加载最新快照
        val snapshot = loadLatestSnapshot()

        // 2. 初始状态
        var currentEquity = snapshot?.accountEquity ?: 10000.0
        var currentPosition = snapshot?.openPosition
        val processedAttemptIds = mutableSetOf<String>()

        // 3. 加载快照之后的日志
        val journals = journalRepository.getJournalsAfter(snapshot?.createdAt ?: 0L)

        // 4. 重放日志以重建状态
        // 首先从历史记录中加载所有已知的尝试 ID，确保幂等性
        historyRepository.getAllRecords().forEach {
            processedAttemptIds.add(it.attemptId.toString())
        }

        for (journal in journals) {
            val attemptIdStr = journal.attemptId.toString()
            processedAttemptIds.add(attemptIdStr)

            // 仅重放成功的交易来更新资金和仓位
            if (journal.executionResult == ExecutionOutcome.ALLOWED) {
                val record = historyRepository.getRecordByAttemptId(journal.attemptId)
                if (record != null && record.status == ExecutionStatus.EXECUTED) {
                    when (record.signalType) {
                        "LONG", "SHORT" -> {
                            currentPosition = PositionState(
                                symbol = record.symbol,
                                side = record.signalType,
                                quantity = record.quantity,
                                entryPrice = record.price,
                                entryTime = record.createdAt,
                                rootAttemptId = record.originalAttemptId ?: record.attemptId
                            )
                        }
                        "CLOSE" -> {
                            currentPosition?.let { pos ->
                                if (pos.symbol == record.symbol) {
                                    val multiplier = if (pos.side == "LONG") 1 else -1
                                    val pnl = (record.price - pos.entryPrice) * pos.quantity * multiplier
                                    currentEquity += pnl
                                    currentPosition = null
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. 验证状态完整性 (示例：确保资金不为负)
        verifyStateIntegrity(currentEquity)

        return EngineRuntimeState(
            accountEquity = currentEquity,
            openPosition = currentPosition,
            processedAttemptIds = processedAttemptIds
        )
    }

    private fun loadLatestSnapshot(): EngineSessionSnapshot? {
        if (!snapshotFile.exists()) return null
        return try {
            gson.fromJson(snapshotFile.readText(), EngineSessionSnapshot::class.java)
        } catch (e: Exception) {
            android.util.Log.e("EngineRecovery", "Failed to load snapshot", e)
            null
        }
    }

    /**
     * 原子保存快照。
     * 指令 8.4-5: Atomic Persistence.
     */
    open fun saveSnapshot(snapshot: EngineSessionSnapshot) {
        val tempFile = File(storageDir, "engine_session.json.tmp")
        try {
            val json = gson.toJson(snapshot)
            java.io.FileOutputStream(tempFile).use { fos ->
                fos.write(json.toByteArray())
                fos.flush()
                fos.fd.sync()
            }
            if (!tempFile.renameTo(snapshotFile)) {
                // 如果 renameTo 失败（跨文件系统等原因），尝试手动覆盖
                if (snapshotFile.exists()) snapshotFile.delete()
                tempFile.renameTo(snapshotFile)
            }
        } catch (e: Exception) {
            android.util.Log.e("EngineRecovery", "Failed to save snapshot", e)
        }
    }

    private fun verifyStateIntegrity(equity: Double) {
        if (equity < 0) {
            android.util.Log.e("EngineRecovery", "Integrity Check Failed: Negative Equity")
        }
    }
}
