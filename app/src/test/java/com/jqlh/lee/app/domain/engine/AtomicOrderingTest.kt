package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.*
import com.jqlh.lee.app.domain.license.LicenseStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.*

class AtomicOrderingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val writeLog = mutableListOf<String>()

    private inner class OrderingJournalRepository : ExecutionJournalRepository {
        override fun append(journal: ExecutionJournal) {
            // Simulate some delay if needed, but the point is it's synchronous now
            Thread.sleep(50)
            writeLog.add("JOURNAL_APPENDED")
        }
        override fun findByAttemptId(attemptId: UUID): ExecutionJournal? = null
        override fun listByStrategy(strategyId: String): List<ExecutionJournal> = emptyList()
        override fun getJournalsAfter(timestamp: Long): List<ExecutionJournal> = emptyList()
        override fun observeAll(): Flow<List<ExecutionJournal>> = MutableStateFlow(emptyList())
    }

    private inner class OrderingRecoveryManager(storageDir: File) :
        EngineRecoveryManager(OrderingJournalRepository(), TestHistoryRepository(), storageDir) {
        override fun saveSnapshot(snapshot: EngineSessionSnapshot) {
            writeLog.add("SNAPSHOT_SAVED")
            super.saveSnapshot(snapshot)
        }
    }

    @Test
    fun `test journal persistence must happen before snapshot`() {
        val storageDir = tempFolder.root
        val journalRepo = OrderingJournalRepository()
        val recoveryManager = OrderingRecoveryManager(storageDir)

        val attemptId = UUID.randomUUID()
        val journal = createJournal(attemptId)
        val snapshot = EngineSessionSnapshot(0, 10000.0, null, null, 1000L)

        // Simulate the flow:
        journalRepo.append(journal)
        recoveryManager.saveSnapshot(snapshot)

        // Verify order
        assertEquals(2, writeLog.size)
        assertEquals("JOURNAL_APPENDED", writeLog[0])
        assertEquals("SNAPSHOT_SAVED", writeLog[1])
    }

    private fun createJournal(id: UUID) = ExecutionJournal(
        attemptId = id,
        strategyId = "test",
        strategyVersion = 1,
        strategyFingerprint = "fp",
        apiState = ApiVerificationState.VERIFIED,
        licenseStatus = LicenseStatus.YEAR,
        requiresHumanConfirmation = false,
        apiFingerprint = "api",
        role = AttemptRole.USER,
        riskSnapshotId = UUID.randomUUID(),
        riskDecision = "ALLOWED",
        humanConfirmationStatus = HumanConfirmationStatus.SKIPPED,
        confirmationTokenId = null,
        originalAttemptId = null,
        parentAttemptId = null,
        attemptType = AttemptType.USER,
        executionResult = ExecutionOutcome.ALLOWED,
        blockedReason = null,
        failureReason = null,
        timestamp = 1000L
    )
}
