package com.jqlh.lee.app.domain.executor

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * 交易执行历史仓库。
 */
interface ExecutionHistoryRepository {
    fun addRecord(record: ExecutionRecord)
    fun getAllRecords(): List<ExecutionRecord>
    fun getRecordByAttemptId(attemptId: UUID): ExecutionRecord?
    fun observeRecords(): Flow<List<ExecutionRecord>>

    // 指令 3.3.3 支持 Replay
    fun saveAttempt(attempt: ExecutionAttempt)
    fun getAttempt(attemptId: UUID): ExecutionAttempt?
}

/**
 * 简单的内存实现。
 */
class InMemoryExecutionHistoryRepository : ExecutionHistoryRepository {
    private val TAG = "ExecutionHistoryRepo"
    private val records = MutableStateFlow<List<ExecutionRecord>>(emptyList())
    private val attempts = mutableMapOf<UUID, ExecutionAttempt>()

    override fun addRecord(record: ExecutionRecord) {
        records.update { current ->
            val index = current.indexOfFirst { it.attemptId == record.attemptId }
            if (index >= 0) {
                // 指令 5.4.4: Replay Single Final State Enforcement
                val existing = current[index]
                if (existing.role == AttemptRole.REPLAY && existing.status != ExecutionStatus.INIT) {
                    current
                } else {
                    current.toMutableList().apply {
                        this[index] = record
                    }
                }
            } else {
                current + record
            }
        }
        // 指令 3.1 补充：PERSISTED 日志
        Log.i(TAG, "[EXECUTION RECORD PERSISTED] id=${record.attemptId}")
    }

    override fun getAllRecords(): List<ExecutionRecord> {
        return records.value
    }

    override fun getRecordByAttemptId(attemptId: UUID): ExecutionRecord? {
        return records.value.find { it.attemptId == attemptId }
    }

    override fun observeRecords(): Flow<List<ExecutionRecord>> {
        return records.asStateFlow().onStart {
            // 指令 3.1 补充：LOADED 日志
            Log.i(TAG, "[EXECUTION TIMELINE LOADED] count=${records.value.size}")
        }
    }

    override fun saveAttempt(attempt: ExecutionAttempt) {
        attempts[attempt.id] = attempt
    }

    override fun getAttempt(attemptId: UUID): ExecutionAttempt? {
        return attempts[attemptId]
    }
}
