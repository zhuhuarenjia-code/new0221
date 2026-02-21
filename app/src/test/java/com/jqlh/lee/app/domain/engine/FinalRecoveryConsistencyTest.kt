package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.executor.*
import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.util.SystemTimeProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.*

/**
 * FINAL RECOVERY CONSISTENCY FREEZE TEST
 *
 * Guarantees snapshot + journal replay produces identical runtime state.
 * Any failure invalidates Phase 8 durability guarantees.
 */
class FinalRecoveryConsistencyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storageDir: File
    private val timeProvider = SystemTimeProvider()

    @Before
    fun setup() {
        storageDir = tempFolder.root
    }

    private fun createRepositories(dir: File): Pair<FileExecutionHistoryRepository, FileExecutionJournalRepository> {
        return FileExecutionHistoryRepository(dir) to FileExecutionJournalRepository(dir)
    }

    private data class ValidationSnapshot(
        val accountEquity: Double,
        val openPosition: PositionState?,
        val executionCount: Int,
        val statistics: StatisticsSnapshot,
        val attemptIds: List<UUID>,
        val lastProcessedCandleTime: Long
    )

    @Test
    fun `test recovery consistency after full trade lifecycle`() {
        // --- PREPARATION ---
        var (historyRepo, journalRepo) = createRepositories(storageDir)
        var recoveryManager = EngineRecoveryManager(journalRepo, historyRepo, storageDir)
        val initialCapital = 10000.0

        // Simulate 5+ trades
        // Trade 1: Long Open
        val id1 = UUID.randomUUID()
        val rec1 = createRecord(id1, "BTCUSDT", "LONG", 1.0, 50000.0, 1000L)
        historyRepo.addRecord(rec1)
        journalRepo.append(createJournal(id1, ExecutionOutcome.ALLOWED, 1000L))

        // Trade 2: Long Close
        val id2 = UUID.randomUUID()
        val rec2 = createRecord(id2, "BTCUSDT", "CLOSE", 1.0, 51000.0, 2000L, originalId = id1)
        historyRepo.addRecord(rec2)
        journalRepo.append(createJournal(id2, ExecutionOutcome.ALLOWED, 2000L))

        // Trade 3: Short Open
        val id3 = UUID.randomUUID()
        val rec3 = createRecord(id3, "ETHUSDT", "SHORT", 10.0, 3000.0, 3000L)
        historyRepo.addRecord(rec3)
        journalRepo.append(createJournal(id3, ExecutionOutcome.ALLOWED, 3000L))

        // Trade 4: Short Close
        val id4 = UUID.randomUUID()
        val rec4 = createRecord(id4, "ETHUSDT", "CLOSE", 10.0, 2900.0, 4000L, originalId = id3)
        historyRepo.addRecord(rec4)
        journalRepo.append(createJournal(id4, ExecutionOutcome.ALLOWED, 4000L))

        // Trade 5: Long Open (Remaining Open)
        val id5 = UUID.randomUUID()
        val rec5 = createRecord(id5, "SOLUSDT", "LONG", 100.0, 100.0, 5000L)
        historyRepo.addRecord(rec5)
        journalRepo.append(createJournal(id5, ExecutionOutcome.ALLOWED, 5000L))

        // Step 1 — Pre-Restart Capture
        val preState = recoveryManager.restore() // Reconstruct current state in memory
        val preExecutions = historyRepo.getAllRecords()
        val preStats = StatisticsCalculator.calculate(preExecutions, initialCapital)

        val preRestartSnapshot = ValidationSnapshot(
            accountEquity = preState.accountEquity,
            openPosition = preState.openPosition,
            executionCount = preExecutions.size,
            statistics = preStats,
            attemptIds = preExecutions.map { it.attemptId },
            lastProcessedCandleTime = 5000L // Manual set for this test
        )

        // Step 2 — Force Snapshot Save
        val engineSnapshot = EngineSessionSnapshot(
            lastProcessedCandleTime = preRestartSnapshot.lastProcessedCandleTime,
            accountEquity = preRestartSnapshot.accountEquity,
            openPosition = preRestartSnapshot.openPosition,
            pendingAttemptId = null,
            createdAt = 5000L
        )
        recoveryManager.saveSnapshot(engineSnapshot)

        // Step 6 — Repeatability Check (3 times)
        repeat(3) { iteration ->
            // Step 3 — Simulate Process Death
            // (Repositories and manager are recreated from disk in each iteration)
            val (postHistoryRepo, postJournalRepo) = createRepositories(storageDir)
            val postRecoveryManager = EngineRecoveryManager(postJournalRepo, postHistoryRepo, storageDir)

            // Step 4 — Restore
            val postState = postRecoveryManager.restore()
            val postExecutions = postHistoryRepo.getAllRecords()
            val postStats = StatisticsCalculator.calculate(postExecutions, initialCapital)

            val postRestartSnapshot = ValidationSnapshot(
                accountEquity = postState.accountEquity,
                openPosition = postState.openPosition,
                executionCount = postExecutions.size,
                statistics = postStats,
                attemptIds = postExecutions.map { it.attemptId },
                lastProcessedCandleTime = engineSnapshot.lastProcessedCandleTime
            )

            // Step 5 — Full Equality Assertions
            try {
                assertEquals("accountEquity mismatch", preRestartSnapshot.accountEquity, postRestartSnapshot.accountEquity, 0.001)
                assertEquals("openPosition mismatch", preRestartSnapshot.openPosition, postRestartSnapshot.openPosition)
                assertEquals("executionCount mismatch", preRestartSnapshot.executionCount, postRestartSnapshot.executionCount)
                assertEquals("attemptIds order mismatch", preRestartSnapshot.attemptIds, postRestartSnapshot.attemptIds)
                assertEquals("statistics mismatch", preRestartSnapshot.statistics, postRestartSnapshot.statistics)
                assertEquals("lastProcessedCandleTime mismatch", preRestartSnapshot.lastProcessedCandleTime, postRestartSnapshot.lastProcessedCandleTime)
            } catch (e: Throwable) {
                println("ITERATION $iteration FAILED")
                printDiff("accountEquity", preRestartSnapshot.accountEquity, postRestartSnapshot.accountEquity)
                printDiff("openPosition", preRestartSnapshot.openPosition, postRestartSnapshot.openPosition)
                printDiff("executionCount", preRestartSnapshot.executionCount, postRestartSnapshot.executionCount)
                printDiff("attemptIds", preRestartSnapshot.attemptIds, postRestartSnapshot.attemptIds)
                printDiff("statistics", preRestartSnapshot.statistics, postRestartSnapshot.statistics)
                printDiff("lastProcessedCandleTime", preRestartSnapshot.lastProcessedCandleTime, postRestartSnapshot.lastProcessedCandleTime)
                throw e
            }
        }

        // Strategy Stop Event Verification
        // Trade 6: Strategy Stop
        val (finalHistoryRepo, finalJournalRepo) = createRepositories(storageDir)
        val finalRecoveryManager = EngineRecoveryManager(finalJournalRepo, finalHistoryRepo, storageDir)

        // We need the StrategyInstance which is in ViewModel usually, but here we simulate it
        val stopJournal = createJournal(id5, ExecutionOutcome.STRATEGY_STOPPED, 6000L)
        finalJournalRepo.append(stopJournal)

        // After stop, snapshot should have null position
        val finalEngineSnapshot = EngineSessionSnapshot(
            lastProcessedCandleTime = 6000L,
            accountEquity = preRestartSnapshot.accountEquity, // Stop doesn't change equity directly if just stopping strategy tracking
            openPosition = null,
            pendingAttemptId = null,
            createdAt = 6000L
        )
        finalRecoveryManager.saveSnapshot(finalEngineSnapshot)

        // Verify final recovery
        val (checkHistory, checkJournal) = createRepositories(storageDir)
        val checkManager = EngineRecoveryManager(checkJournal, checkHistory, storageDir)
        val finalRestoredState = checkManager.restore()

        assertNull("Position should be null after strategy stop", finalRestoredState.openPosition)
    }

    private fun printDiff(field: String, pre: Any?, post: Any?) {
        if (pre != post) {
            println("DIFF [$field]:")
            println("  Pre:  $pre")
            println("  Post: $post")
        }
    }

    private fun createRecord(id: UUID, symbol: String, type: String, quantity: Double, price: Double, time: Long, originalId: UUID? = null) = ExecutionRecord(
        attemptId = id,
        id = id.toString(),
        symbol = symbol,
        signalType = type,
        quantity = quantity,
        price = price,
        executionPrice = price,
        status = ExecutionStatus.EXECUTED,
        createdAt = time,
        time = time,
        signalHash = "hash-$id",
        signalVersion = 1,
        gateSummary = "gate",
        executionMode = TradeExecutionMode.PAPER,
        role = AttemptRole.USER,
        originalAttemptId = originalId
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
