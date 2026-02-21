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
import java.util.*

class EngineRecoveryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var journalRepo: ExecutionJournalRepository
    private lateinit var historyRepo: ExecutionHistoryRepository
    private lateinit var recoveryManager: EngineRecoveryManager

    @Before
    fun setup() {
        journalRepo = TestJournalRepository()
        historyRepo = TestHistoryRepository()
        recoveryManager = EngineRecoveryManager(journalRepo, historyRepo, tempFolder.root)
    }

    @Test
    fun `test recovery from scratch without snapshot`() {
        // Given: some journals and history
        val attemptId = UUID.randomUUID()
        historyRepo.addRecord(createExecutedRecord(attemptId, "LONG", 50000.0, 1000L))
        journalRepo.append(createJournal(attemptId, ExecutionOutcome.ALLOWED, 1000L))

        // When: restore
        val state = recoveryManager.restore()

        // Then:
        assertEquals(10000.0, state.accountEquity, 0.001)
        assertNotNull(state.openPosition)
        assertEquals("LONG", state.openPosition?.side)
        assertTrue(state.processedAttemptIds.contains(attemptId.toString()))
    }

    @Test
    fun `test recovery with snapshot and later journals`() {
        // Given: a snapshot at t=1000
        val snapshot = EngineSessionSnapshot(
            lastProcessedCandleTime = 1000L,
            accountEquity = 10000.0,
            openPosition = PositionState("BTCUSDT", "LONG", 1.0, 50000.0, 500L, UUID.randomUUID()),
            pendingAttemptId = null,
            createdAt = 1000L
        )
        recoveryManager.saveSnapshot(snapshot)

        // And: a close journal at t=2000
        val closeId = UUID.randomUUID()
        historyRepo.addRecord(createExecutedRecord(closeId, "CLOSE", 55000.0, 2000L))
        journalRepo.append(createJournal(closeId, ExecutionOutcome.ALLOWED, 2000L))

        // When: restore
        val state = recoveryManager.restore()

        // Then: PnL = (55000 - 50000) * 1 = 5000. Equity = 10000 + 5000 = 15000
        assertEquals(15000.0, state.accountEquity, 0.001)
        assertNull(state.openPosition)
        assertTrue(state.processedAttemptIds.contains(closeId.toString()))
    }

    private fun createExecutedRecord(id: UUID, type: String, price: Double, time: Long) = ExecutionRecord(
        attemptId = id,
        id = id.toString(),
        symbol = "BTCUSDT",
        signalType = type,
        quantity = 1.0,
        price = price,
        executionPrice = price,
        status = ExecutionStatus.EXECUTED,
        createdAt = time,
        time = time,
        signalHash = "hash",
        signalVersion = 1,
        gateSummary = "",
        executionMode = TradeExecutionMode.PAPER,
        role = AttemptRole.USER
    )

    private fun createJournal(id: UUID, outcome: ExecutionOutcome, time: Long) = ExecutionJournal(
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
        executionResult = outcome,
        blockedReason = null,
        failureReason = null,
        timestamp = time
    )
}

class TestJournalRepository : ExecutionJournalRepository {
    private val journals = mutableListOf<ExecutionJournal>()
    override fun append(journal: ExecutionJournal) { journals.add(journal) }
    override fun findByAttemptId(attemptId: UUID) = journals.find { it.attemptId == attemptId }
    override fun listByStrategy(strategyId: String) = journals.filter { it.strategyId == strategyId }
    override fun getJournalsAfter(timestamp: Long) = journals.filter { it.timestamp > timestamp }
    override fun observeAll(): Flow<List<ExecutionJournal>> = MutableStateFlow(journals)
}

class TestHistoryRepository : ExecutionHistoryRepository {
    private val records = mutableMapOf<UUID, ExecutionRecord>()
    override fun addRecord(record: ExecutionRecord) { records[record.attemptId] = record }
    override fun getAllRecords() = records.values.toList()
    override fun getRecordByAttemptId(attemptId: UUID) = records[attemptId]
    override fun observeRecords(): Flow<List<ExecutionRecord>> = MutableStateFlow(records.values.toList())
    override fun saveAttempt(attempt: ExecutionAttempt) {}
    override fun getAttempt(attemptId: UUID): ExecutionAttempt? = null
}
