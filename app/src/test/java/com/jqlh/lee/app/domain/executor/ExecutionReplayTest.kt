package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.*

class ExecutionReplayTest {

    private lateinit var replayEngine: ExecutionReplayEngine
    private val strategyDef = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26), isDeterministic = true)
    private val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "1", 10)
    private val signalSnapshot = SignalSnapshot.fromTradeSignal(signal)
    private val rootId = UUID.randomUUID()

    @Before
    fun setup() {
        replayEngine = ExecutionReplayEngine()
    }

    private fun createAttempt(snapshot: GateSnapshot): ExecutionAttempt {
        val frozenSnapshot = snapshot.copy(
            timeSourceType = SnapshotSource.SNAPSHOT,
            source = SnapshotSource.SNAPSHOT
        ).freeze(
            decision = GateResult.PENDING, // Allow evaluation for tests
            source = SnapshotSource.SNAPSHOT,
            timeSourceType = SnapshotSource.SNAPSHOT,
            frozenAt = snapshot.timestamp
        )

        return ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyDef,
            gateSnapshot = frozenSnapshot,
            signalSnapshot = signalSnapshot,
            role = AttemptRole.REPLAY,
            originalAttemptId = rootId,
            executionMode = TradeExecutionMode.PAPER
        )
    }

    private fun seedOriginal(attemptId: UUID, status: ExecutionStatus = ExecutionStatus.EXECUTED) {
        val record = ExecutionRecord(
            attemptId = attemptId,
            id = attemptId.toString(),
            symbol = "BTC-USDT",
            createdAt = 0L,
            time = 0L,
            signalHash = "HASH",
            signalType = "LONG",
            signalVersion = 1,
            gateSummary = "PASS",
            executionMode = TradeExecutionMode.PAPER,
            role = AttemptRole.USER,
            status = status
        )
        replayEngine.seedRecord(record)
    }

    @Test
    fun `test replay BLOCKED due to API_NOT_VERIFIED`() {
        seedOriginal(rootId)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.NOT_VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = true,
            licenseResult = GateResult.ALLOW,
            riskResult = GateResult.ALLOW,
            timestamp = 123456789L
        )
        val attempt = createAttempt(snapshot)

        // Assume original was also blocked
        val result = replayEngine.replay(attempt, ExecutionStatus.DENIED_HARD_GATE)

        assertTrue(result.isDeterministic)
        val decision = result.decision
        assertTrue(decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.API_NOT_VERIFIED, (decision as DecisionResult.Blocked).reason)
    }

    @Test
    fun `test replay BLOCKED due to SAFETY_DENIED`() {
        seedOriginal(rootId)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = true,
            licenseResult = GateResult.ALLOW,
            riskResult = GateResult.ALLOW
        )
        val attempt = createAttempt(snapshot)

        // Simulate Safety Gate DENY
        val result = replayEngine.replay(attempt, originalStatus = ExecutionStatus.DENIED_HARD_GATE, safetyDecision = GateDecision.DENY)

        val decision = result.decision
        assertTrue(decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.SAFETY_DENIED, (decision as DecisionResult.Blocked).reason)
    }

    @Test
    fun `test replay ALLOWED with reused snapshot results`() {
        seedOriginal(rootId)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = true,
            licenseResult = GateResult.ALLOW,
            riskResult = GateResult.ALLOW,
            confirmationResult = GateResult.ALLOW
        )
        val attempt = createAttempt(snapshot)

        val result = replayEngine.replay(attempt, originalStatus = ExecutionStatus.EXECUTED)

        assertTrue(result.decision is DecisionResult.Allowed)
        assertTrue(result.isDeterministic)
    }

    @Test
    fun `test replay BLOCKED due to non-deterministic strategy`() {
        seedOriginal(rootId)
        val strategyNonDet = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26), isDeterministic = false)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = false,
            licenseResult = GateResult.ALLOW,
            riskResult = GateResult.ALLOW
        )
        val attempt = createAttempt(snapshot).copy(strategyDefinition = strategyNonDet)

        val result = replayEngine.replay(attempt, originalStatus = ExecutionStatus.EXECUTED)

        assertTrue(result.decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.REPLAY_NOT_DETERMINISTIC, (result.decision as DecisionResult.Blocked).reason)
    }

    @Test
    fun `test replay BLOCKED due to missing snapshot results`() {
        seedOriginal(rootId)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = false,
            licenseResult = GateResult.PENDING // MISSING
        )
        val attempt = createAttempt(snapshot)

        val result = replayEngine.replay(attempt, originalStatus = ExecutionStatus.EXECUTED)

        assertTrue(result.decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.REPLAY_SNAPSHOT_MISSING, (result.decision as DecisionResult.Blocked).reason)
    }

    @Test
    fun `test replay BLOCKED due to original gate denial`() {
        seedOriginal(rootId, status = ExecutionStatus.DENIED_HARD_GATE)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = false,
            licenseResult = GateResult.ALLOW,
            riskResult = GateResult.DENY // Original denied
        )
        val attempt = createAttempt(snapshot)

        val result = replayEngine.replay(attempt, ExecutionStatus.DENIED_HARD_GATE)

        assertTrue(result.decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.REPLAY_ORIGINAL_GATE_NOT_PASSED, (result.decision as DecisionResult.Blocked).reason)
    }

    @Test
    fun `test replay deterministic failure`() {
        seedOriginal(rootId)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            requiresHumanConfirmation = false,
            licenseResult = GateResult.ALLOW,
            riskResult = GateResult.ALLOW
        )
        val attempt = createAttempt(snapshot)

        // Original was EXECUTED, but if current decision is Blocked (e.g. forced safety deny)
        val result = replayEngine.replay(attempt, originalStatus = ExecutionStatus.FAILED, safetyDecision = GateDecision.DENY)

        assertFalse(result.isDeterministic)
        assertEquals(BlockedReason.REPLAY_NOT_DETERMINISTIC, result.blockedReason)
    }
}
