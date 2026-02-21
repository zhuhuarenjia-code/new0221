package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.auth.ApiCredentialProvider
import com.jqlh.lee.app.domain.guard.ExecutionGuard
import com.jqlh.lee.app.domain.license.LicenseManager
import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.*

class ExecutionIdentityTest {

    private lateinit var mockGuard: ExecutionGuard
    private lateinit var mockLicenseManager: LicenseManager
    private lateinit var mockSafetyGate: FinalTradeSafetyGate
    private lateinit var mockApiRepo: ApiVerificationStateRepository
    private lateinit var confirmationStore: HumanConfirmationStore
    private lateinit var historyRepository: ExecutionHistoryRepository
    private lateinit var journalRepository: ExecutionJournalRepository
    private lateinit var timeProvider: com.jqlh.lee.app.domain.util.DeterministicTimeProvider
    private lateinit var executor: GuardedTradeExecutor

    @Before
    fun setup() {
        mockGuard = object : ExecutionGuard {
            override fun canExecute(signal: StrategySignal): Boolean = true
        }
        mockLicenseManager = object : LicenseManager {
            override fun getStatus(): LicenseStatus = LicenseStatus.YEAR
        }
        mockSafetyGate = object : FinalTradeSafetyGate {
            override fun check(context: TradeContext): GateDecision = GateDecision.ALLOW
        }
        mockApiRepo = DefaultApiVerificationStateRepository().apply {
            setRecord(ApiVerificationRecord(ApiVerificationState.VERIFIED))
        }
        confirmationStore = DefaultHumanConfirmationStore()
        historyRepository = InMemoryExecutionHistoryRepository()
        journalRepository = InMemoryExecutionJournalRepository()
        timeProvider = com.jqlh.lee.app.domain.util.DeterministicTimeProvider(0L)

        executor = GuardedTradeExecutor(
            delegateProvider = { NoOpTradeExecutor() },
            guard = mockGuard,
            licenseManager = mockLicenseManager,
            safetyGate = mockSafetyGate,
            humanConfirmationGate = HumanConfirmationGate(confirmationStore),
            apiVerificationRepository = mockApiRepo,
            confirmationStore = confirmationStore,
            historyRepository = historyRepository,
            journalRepository = journalRepository,
            timeProvider = timeProvider
        )
    }

    private fun recordOriginalSuccess(id: UUID) {
        val record = ExecutionRecord(
            attemptId = id,
            id = id.toString(),
            createdAt = timeProvider.now(),
            time = timeProvider.now(),
            signalHash = "hash",
            signalType = "LONG",
            signalVersion = 1,
            gateSummary = "summary",
            executionMode = TradeExecutionMode.REAL,
            role = AttemptRole.USER,
            status = ExecutionStatus.EXECUTED
        )
        historyRepository.addRecord(record)
    }

    private fun createAttempt(mode: TradeExecutionMode, role: AttemptRole = AttemptRole.USER): ExecutionAttempt {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)
        val strategyDef = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26), isDeterministic = true, createdAt = timeProvider.now())
        val snapshot = GateSnapshot.allPass().let {
            if (role == AttemptRole.REPLAY) {
                it.copy(licenseResult = GateResult.ALLOW, riskResult = GateResult.ALLOW, timestamp = timeProvider.now())
                  .freeze(GateResult.ALLOW, frozenAt = timeProvider.now())
            } else it.copy(timestamp = timeProvider.now())
        }
        return ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyDef,
            gateSnapshot = snapshot,
            signalSnapshot = SignalSnapshot.fromTradeSignal(signal, timeProvider),
            riskSnapshot = RiskSnapshot(
                maxOrderSize = 1.0,
                maxNotional = 10000.0,
                maxOpenPositions = 5,
                strategyRiskCap = 5000.0,
                currentOpenPositions = 0,
                currentStrategyNotional = 0.0
            ),
            executionMode = mode,
            role = role
        )
    }

    @Test
    fun `Test 1 - Normal REAL execution (USER)`() {
        val attempt = createAttempt(TradeExecutionMode.REAL)

        // Mock confirmation token for success path
        confirmationStore.put(
            signalHash = attempt.signal.hash(),
            attemptId = attempt.id,
            strategyId = attempt.strategyDefinition.strategyId,
            strategyVersion = attempt.strategyDefinition.version,
            strategyFingerprint = attempt.strategyDefinition.fingerprint,
            ttlMillis = 30000,
            timeProvider = timeProvider
        )

        val result = executor.executeAndVerify(attempt, AttemptRole.USER)

        assertTrue(result is ExecutionResult.Allowed)
        val journal = journalRepository.findByAttemptId(attempt.id)
        assertNotNull(journal)
        assertEquals(AttemptRole.USER, journal!!.role)
        assertEquals(TradeExecutionMode.REAL, attempt.executionMode)
    }

    @Test
    fun `Test 2 - Replay execution (PAPER)`() {
        val originalId = UUID.randomUUID()
        recordOriginalSuccess(originalId)
        val attempt = createAttempt(TradeExecutionMode.PAPER, AttemptRole.REPLAY).copy(
            originalAttemptId = originalId
        )

        // Mock confirmation
        confirmationStore.put(
            signalHash = attempt.signal.hash(),
            attemptId = originalId, // 令牌归属于原始尝试
            strategyId = attempt.strategyDefinition.strategyId,
            strategyVersion = attempt.strategyDefinition.version,
            strategyFingerprint = attempt.strategyDefinition.fingerprint,
            ttlMillis = 30000,
            timeProvider = timeProvider
        )

        val result = executor.executeAndVerify(attempt, AttemptRole.REPLAY)

        assertTrue(result is ExecutionResult.Allowed)
        val journal = journalRepository.findByAttemptId(attempt.id)
        assertNotNull(journal)
        assertEquals(AttemptRole.REPLAY, journal!!.role)
        assertEquals(TradeExecutionMode.PAPER, attempt.executionMode)
    }

    @Test
    fun `Test 3 - Forbidden Replay + REAL`() {
        val originalId = UUID.randomUUID()
        recordOriginalSuccess(originalId)
        val attempt = createAttempt(TradeExecutionMode.REAL, AttemptRole.REPLAY).copy(
            originalAttemptId = originalId
        )

        val result = executor.executeAndVerify(attempt, AttemptRole.REPLAY)

        assertTrue(result is ExecutionResult.Denied)
        assertEquals("Replay execution is forbidden in REAL mode", (result as ExecutionResult.Denied).technicalReason)

        val journal = journalRepository.findByAttemptId(attempt.id)
        assertNotNull(journal)
        assertEquals(AttemptRole.REPLAY, journal!!.role)
        assertEquals(ExecutionOutcome.BLOCKED, journal!!.executionResult)
        assertEquals(BlockedReason.REPLAY_DENIED_HARD_GATE, journal!!.blockedReason)
    }
}
