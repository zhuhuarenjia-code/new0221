package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.auth.ApiCredentialProvider
import com.jqlh.lee.app.domain.guard.ExecutionGuard
import com.jqlh.lee.app.domain.license.LicenseManager
import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyDefinition
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.*

class GuardedTradeExecutorTest {

    private lateinit var mockGuard: ExecutionGuard
    private var guardAllowed = true

    private lateinit var mockLicenseManager: LicenseManager
    private lateinit var mockCredentialProvider: ApiCredentialProvider
    private lateinit var mockSafetyGate: FinalTradeSafetyGate
    private lateinit var mockApiRepo: ApiVerificationStateRepository
    private lateinit var confirmationStore: HumanConfirmationStore
    private lateinit var humanConfirmationGate: HumanConfirmationGate
    private lateinit var historyRepository: ExecutionHistoryRepository
    private lateinit var journalRepository: ExecutionJournalRepository

    private lateinit var executor: GuardedTradeExecutor

    @Before
    fun setup() {
        guardAllowed = true
        mockGuard = object : ExecutionGuard {
            override fun canExecute(signal: StrategySignal): Boolean = guardAllowed
        }
        mockLicenseManager = object : LicenseManager {
            override fun getStatus(): LicenseStatus = if (guardAllowed) LicenseStatus.YEAR else LicenseStatus.EXPIRED
        }
        mockCredentialProvider = object : ApiCredentialProvider {
            override fun getApiKey(): String? = "key"
            override fun getSecretKey(): String? = "secret"
            override fun getPassphrase(): String? = "pass"
        }
        mockSafetyGate = object : FinalTradeSafetyGate {
            override fun check(context: TradeContext): GateDecision = GateDecision.ALLOW
        }
        mockApiRepo = DefaultApiVerificationStateRepository().apply {
            setRecord(ApiVerificationRecord(ApiVerificationState.VERIFIED, "key|secret|pass".hashCode().toString()))
        }
        confirmationStore = DefaultHumanConfirmationStore()
        humanConfirmationGate = HumanConfirmationGate(confirmationStore)
        historyRepository = InMemoryExecutionHistoryRepository()
        journalRepository = InMemoryExecutionJournalRepository()

        executor = GuardedTradeExecutor(
            delegateProvider = { PaperExecutor() },
            guard = mockGuard,
            licenseManager = mockLicenseManager,
            safetyGate = mockSafetyGate,
            humanConfirmationGate = humanConfirmationGate,
            apiVerificationRepository = mockApiRepo,
            confirmationStore = confirmationStore,
            historyRepository = historyRepository,
            journalRepository = journalRepository
        )
    }

    private fun createAttempt(signal: TradeSignal, snapshot: GateSnapshot = GateSnapshot.allPass()): ExecutionAttempt {
        val strategyDef = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26))
        return ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyDef,
            gateSnapshot = snapshot,
            signalSnapshot = SignalSnapshot.fromTradeSignal(signal)
        )
    }

    @Test
    fun `test journal is appended on terminal state (ALLOWED)`() {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = true,
            frozen = false
        )
        val attempt = createAttempt(signal, snapshot)

        // 1. Initial execution (NeedHumanConfirmation) - Should append to Journal (6.3-A1)
        executor.executeAndVerify(attempt)

        val journals = journalRepository.listByStrategy(attempt.strategyDefinition.strategyId)
        assertEquals(1, journals.size)

        // 2. Mock confirmation
        confirmationStore.put(
            signalHash = signal.hash(),
            attemptId = attempt.id,
            strategyId = attempt.strategyDefinition.strategyId,
            strategyVersion = attempt.strategyDefinition.version,
            strategyFingerprint = attempt.strategyDefinition.fingerprint,
            ttlMillis = 30000
        )

        // 3. Re-execution (Allowed) - Terminal, should append
        // 指令 5.4.1.3: 必须使用 CONFIRM_CONTINUE，并关联原始尝试
        // 指令 6.1-b: 必须使用冻结快照
        // 指令 6.3-C1: 必须有独立 ID
        val frozenSnapshot = attempt.gateSnapshot.freeze(
            decision = GateResult.ALLOW,
            timeSourceType = SnapshotSource.REALTIME // Align with SystemTimeProvider in tests
        )
        val confirmAttempt = attempt.copy(
            id = UUID.randomUUID(),
            role = AttemptRole.CONFIRM_CONTINUE,
            originalAttemptId = attempt.id,
            gateSnapshot = frozenSnapshot
        )
        executor.executeAndVerify(confirmAttempt, role = AttemptRole.CONFIRM_CONTINUE)

        val journals2 = journalRepository.listByStrategy(attempt.strategyDefinition.strategyId)
        // Note: In 6.3-A1, USER attempt with WAITING_CONFIRMATION also appends to journal
        assertEquals(2, journals2.size)

        val journal1 = journals2.find { it.attemptId == attempt.id }
        assertEquals(ExecutionOutcome.WAITING_CONFIRMATION, journal1?.executionResult)

        val journal2 = journals2.find { it.attemptId == confirmAttempt.id }
        assertEquals(ExecutionOutcome.ALLOWED, journal2?.executionResult)
        assertEquals(attempt.strategyDefinition.fingerprint, journal2?.strategyFingerprint)
    }

    @Test
    fun `test journal is appended on terminal state (BLOCKED)`() {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)
        // Invalid API snapshot -> BLOCKED immediately
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.INVALID,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = true,
            frozen = false
        )
        val attempt = createAttempt(signal, snapshot)

        executor.executeAndVerify(attempt)

        val journals = journalRepository.listByStrategy(attempt.strategyDefinition.strategyId)
        assertEquals(1, journals.size)
        assertEquals(ExecutionOutcome.BLOCKED, journals[0].executionResult)
        assertEquals("API invalid", journals[0].failureReason)
    }

    @Test
    fun `test journal is appended on terminal state (FAILED)`() {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = true,
            frozen = false
        )
        val attempt = createAttempt(signal, snapshot)

        // 1. USER Attempt - WAITING_CONFIRMATION
        executor.executeAndVerify(attempt)

        // 2. Mock confirmation
        confirmationStore.put(
            signalHash = signal.hash(),
            attemptId = attempt.id,
            strategyId = attempt.strategyDefinition.strategyId,
            strategyVersion = attempt.strategyDefinition.version,
            strategyFingerprint = attempt.strategyDefinition.fingerprint,
            ttlMillis = 30000
        )

        // 2. Mock a failure by having delegate throw exception
        val executorWithFailure = GuardedTradeExecutor(
            delegateProvider = {
                object : TradeExecutor {
                    override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult = throw Exception("Network Error")
                    override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult = throw Exception("Network Error")
                }
            },
            guard = mockGuard,
            licenseManager = mockLicenseManager,
            safetyGate = mockSafetyGate,
            humanConfirmationGate = humanConfirmationGate,
            apiVerificationRepository = mockApiRepo,
            confirmationStore = confirmationStore,
            historyRepository = historyRepository,
            journalRepository = journalRepository
        )

        // 指令 5.4.1.3: 必须使用 CONFIRM_CONTINUE，并关联原始尝试
        // 指令 6.1-b: 必须使用冻结快照
        // 指令 6.3-C1: 必须有独立 ID
        val frozenSnapshot = attempt.gateSnapshot.freeze(
            decision = GateResult.ALLOW,
            timeSourceType = SnapshotSource.REALTIME // Align with SystemTimeProvider in tests
        )
        val confirmAttemptWithFailure = attempt.copy(
            id = UUID.randomUUID(),
            role = AttemptRole.CONFIRM_CONTINUE,
            originalAttemptId = attempt.id,
            gateSnapshot = frozenSnapshot
        )
        executorWithFailure.executeAndVerify(confirmAttemptWithFailure, role = AttemptRole.CONFIRM_CONTINUE)

        val journals = journalRepository.listByStrategy(attempt.strategyDefinition.strategyId)
        // In 6.3-A1, USER attempt with WAITING_CONFIRMATION also appends to journal
        assertEquals(2, journals.size)
        val journalFail = journals.find { it.attemptId == confirmAttemptWithFailure.id }
        assertEquals(ExecutionOutcome.FAILED_EXECUTION, journalFail?.executionResult)
        assertEquals("Network Error", journalFail?.failureReason)
    }

    @Test
    fun `test strategy versioning - journals are distinct for different versions`() {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)

        // Version 1
        val strategyV1 = StrategyFactory.createNew("TEST_STRAT", null, EmaCrossParams(12, 26))
        val attemptV1 = ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyV1,
            gateSnapshot = GateSnapshot.allPass(),
            signalSnapshot = SignalSnapshot.fromTradeSignal(signal)
        )
        executor.executeAndVerify(attemptV1)

        // Version 2 (different params)
        val strategyV2 = StrategyFactory.createNew("TEST_STRAT", strategyV1, EmaCrossParams(10, 20))
        val attemptV2 = ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyV2,
            gateSnapshot = GateSnapshot.allPass(),
            signalSnapshot = SignalSnapshot.fromTradeSignal(signal)
        )
        executor.executeAndVerify(attemptV2)

        val journalsV1 = journalRepository.listByStrategy("TEST_STRAT").filter { it.strategyVersion == 1 }
        val journalsV2 = journalRepository.listByStrategy("TEST_STRAT").filter { it.strategyVersion == 2 }

        assertEquals(1, journalsV1.size)
        assertEquals(1, journalsV2.size)
        assertNotEquals("Fingerprints should be different for different versions",
            journalsV1[0].strategyFingerprint, journalsV2[0].strategyFingerprint)
    }

    @Test
    fun `test risk gate integration - execution denied by risk`() {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "100.0", 10)
        val riskSnapshot = RiskSnapshot(
            maxOrderSize = 1.0, // Signal is 100.0
            maxNotional = 10000.0,
            maxOpenPositions = 5,
            strategyRiskCap = 5000.0,
            currentOpenPositions = 0,
            currentStrategyNotional = 0.0
        )
        val attempt = createAttempt(signal, GateSnapshot.allPass()).copy(riskSnapshot = riskSnapshot)

        val result = executor.executeAndVerify(attempt)

        assertTrue(result is ExecutionResult.Denied)
        assertTrue((result as ExecutionResult.Denied).technicalReason.contains("exceeds limit"))

        val journal = journalRepository.findByAttemptId(attempt.id)
        assertNotNull(journal)
        assertEquals("DENY", journal!!.riskDecision)
        assertEquals(BlockedReason.RISK_DENIED, journal!!.blockedReason)
    }
}
