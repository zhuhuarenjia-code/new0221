package com.jqlh.lee.app.domain.executor

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * 执行日志仓库。
 * 指令 4.2.2：Append-only 审计存储。
 */
interface ExecutionJournalRepository {
    fun append(journal: ExecutionJournal)
    fun findByAttemptId(attemptId: UUID): ExecutionJournal?
    fun listByStrategy(strategyId: String): List<ExecutionJournal>
    fun getJournalsAfter(timestamp: Long): List<ExecutionJournal>
    fun observeAll(): Flow<List<ExecutionJournal>>
}

/**
 * 内存实现。
 */
class InMemoryExecutionJournalRepository : ExecutionJournalRepository {
    private val TAG = "ExecutionJournalRepo"
    private val journals = MutableStateFlow<List<ExecutionJournal>>(emptyList())

    override fun getJournalsAfter(timestamp: Long): List<ExecutionJournal> {
        return journals.value.filter { it.timestamp > timestamp }.sortedBy { it.timestamp }
    }

    override fun append(journal: ExecutionJournal) {
        if (journals.value.any { it.attemptId == journal.attemptId }) {
            // 指令要求：append 只能写一次（基于 attemptId）
            // 但在生命周期中，INIT 产生一次，Terminal 产生一次。
            // 修正：INIT 只是内存中的中间态，只有 terminal 才真正 append 进 Repo
            // 或者：Repo 支持状态迁移？ 不，指令说“不允许 update / delete”。
            // 重新理解指令 4.2.3: "INIT 时生成 Journal ... BLOCKED / ALLOWED / FAILED 时 finalize 并 append"
            // 这意味着只有最终状态才调用 append。
            Log.e(TAG, "[AUDIT ERROR] Journal already exists for attemptId=${journal.attemptId}")
            return
        }
        journals.update { it + journal }
        // 指令 4.2.5：结构化日志 (指令 6.2-b: 已统一由 Executor 发射 [JOURNAL] 日志)
        // val logMsg = "[JOURNAL APPENDED] attemptId=${journal.attemptId}, strategyId=${journal.strategyId}, version=${journal.strategyVersion}, result=${journal.executionResult}"
        // Log.i("ExecutionJournal", logMsg)
    }

    override fun findByAttemptId(attemptId: UUID): ExecutionJournal? {
        return journals.value.find { it.attemptId == attemptId }
    }

    override fun listByStrategy(strategyId: String): List<ExecutionJournal> {
        return journals.value.filter { it.strategyId == strategyId }
    }

    override fun observeAll(): Flow<List<ExecutionJournal>> {
        return journals.asStateFlow()
    }
}
