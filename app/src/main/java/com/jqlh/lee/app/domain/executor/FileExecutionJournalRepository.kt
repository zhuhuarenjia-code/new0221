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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * 基于文件的执行日志仓库实现。
 * Phase 7.5-Persistence: 确保执行日志在 App 重启后不丢失。
 */
class FileExecutionJournalRepository(
    private val storageDir: File
) : ExecutionJournalRepository {

    private val gson = GsonUtils.gson

    private val TAG = "FileExecutionJournalRepo"
    private val journalsFile = File(storageDir, "execution_journals.json")
    private val _journals = MutableStateFlow<List<ExecutionJournal>>(emptyList())
    private val ioScope = CoroutineScope(Dispatchers.IO)

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        try {
            if (journalsFile.exists()) {
                val json = journalsFile.readText()
                val type = object : TypeToken<List<ExecutionJournal>>() {}.type
                val loaded: List<ExecutionJournal> = gson.fromJson(json, type) ?: emptyList()
                _journals.value = loaded
                Log.i(TAG, "[LOADED] ${loaded.size} journals from disk")
            }
        } catch (e: Exception) {
            Log.e(TAG, "[PERSISTENCE_CORRUPTED] Failed to load journals from disk", e)
        }
    }

    private fun saveToDisk() {
        try {
            val json = gson.toJson(_journals.value)
            java.io.FileOutputStream(journalsFile).use { fos ->
                fos.write(json.toByteArray())
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save journals to disk", e)
        }
    }

    override fun append(journal: ExecutionJournal) {
        if (_journals.value.any { it.attemptId == journal.attemptId }) {
            Log.e(TAG, "[AUDIT ERROR] Journal already exists for attemptId=${journal.attemptId}")
            return
        }
        _journals.update { it + journal }
        saveToDisk()
        Log.i(TAG, "[JOURNAL PERSISTED] attemptId=${journal.attemptId}")
    }

    override fun findByAttemptId(attemptId: UUID): ExecutionJournal? {
        return _journals.value.find { it.attemptId == attemptId }
    }

    override fun listByStrategy(strategyId: String): List<ExecutionJournal> {
        return _journals.value.filter { it.strategyId == strategyId }
    }

    override fun getJournalsAfter(timestamp: Long): List<ExecutionJournal> {
        return _journals.value.filter { it.timestamp > timestamp }.sortedBy { it.timestamp }
    }

    override fun observeAll(): Flow<List<ExecutionJournal>> {
        return _journals.asStateFlow()
    }
}
