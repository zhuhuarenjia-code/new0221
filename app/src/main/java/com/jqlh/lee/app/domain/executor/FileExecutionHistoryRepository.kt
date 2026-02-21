package com.jqlh.lee.app.domain.executor

import android.util.Log
import com.google.gson.reflect.TypeToken
import com.jqlh.lee.app.util.GsonUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * 基于文件的交易执行历史仓库实现。
 * Phase 7.5-Persistence: 确保交易事实在 App 重启后不丢失。
 */
class FileExecutionHistoryRepository(
    private val storageDir: File
) : ExecutionHistoryRepository {

    private val gson = GsonUtils.gson

    private val TAG = "FileExecutionHistoryRepo"
    private val recordsFile = File(storageDir, "execution_records.json")
    private val attemptsDir = File(storageDir, "attempts").apply { mkdirs() }

    private val _records = MutableStateFlow<List<ExecutionRecord>>(emptyList())
    private val attemptsCache = mutableMapOf<UUID, ExecutionAttempt>()
    private val ioScope = CoroutineScope(Dispatchers.IO)

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        try {
            if (recordsFile.exists()) {
                val json = recordsFile.readText()
                val type = object : TypeToken<List<ExecutionRecord>>() {}.type
                val loaded: List<ExecutionRecord> = gson.fromJson(json, type) ?: emptyList()
                _records.value = loaded
                Log.i(TAG, "[LOADED] ${loaded.size} records from disk")
            }
        } catch (e: Exception) {
            Log.e(TAG, "[PERSISTENCE_CORRUPTED] Failed to load records from disk", e)
        }
    }

    private fun saveToDisk() {
        try {
            val json = gson.toJson(_records.value)
            java.io.FileOutputStream(recordsFile).use { fos ->
                fos.write(json.toByteArray())
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save records to disk", e)
        }
    }

    override fun addRecord(record: ExecutionRecord) {
        _records.update { current ->
            val index = current.indexOfFirst { it.attemptId == record.attemptId }
            if (index >= 0) {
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
        saveToDisk()
        Log.i(TAG, "[EXECUTION RECORD PERSISTED] id=${record.attemptId}")
    }

    override fun getAllRecords(): List<ExecutionRecord> {
        return _records.value
    }

    override fun getRecordByAttemptId(attemptId: UUID): ExecutionRecord? {
        return _records.value.find { it.attemptId == attemptId }
    }

    override fun observeRecords(): Flow<List<ExecutionRecord>> {
        return _records.asStateFlow()
            .onStart {
                Log.i(TAG, "[EXECUTION TIMELINE OBSERVED] count=${_records.value.size}")
            }
    }

    override fun saveAttempt(attempt: ExecutionAttempt) {
        attemptsCache[attempt.id] = attempt
        try {
            val file = File(attemptsDir, "${attempt.id}.json")
            val json = gson.toJson(attempt)
            java.io.FileOutputStream(file).use { fos ->
                fos.write(json.toByteArray())
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save attempt ${attempt.id} to disk", e)
        }
    }

    override fun getAttempt(attemptId: UUID): ExecutionAttempt? {
        attemptsCache[attemptId]?.let { return it }

        return try {
            val file = File(attemptsDir, "$attemptId.json")
            if (file.exists()) {
                val json = file.readText()
                val attempt = gson.fromJson(json, ExecutionAttempt::class.java)
                if (attempt != null) {
                    attemptsCache[attemptId] = attempt
                }
                attempt
            } else null
        } catch (e: Exception) {
            Log.e(TAG, "[PERSISTENCE_CORRUPTED] Failed to load attempt $attemptId from disk", e)
            null
        }
    }
}
