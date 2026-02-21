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

class RiskGateTest {

    private lateinit var replayEngine: ExecutionReplayEngine
    private val strategyDef = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26))
    private val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "10.0", 10)
    private val signalSnapshot = SignalSnapshot.fromTradeSignal(signal)

    @Before
    fun setup() {
        replayEngine = ExecutionReplayEngine()
    }

    private fun createAttempt(riskSnapshot: RiskSnapshot): ExecutionAttempt {
        // Use non-frozen snapshot for Risk Gate evaluation tests
        val snapshot = GateSnapshot.allPass().copy(
            timeSourceType = SnapshotSource.SNAPSHOT,
            source = SnapshotSource.SNAPSHOT,
            frozen = false,
            id = null
        )

        return ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyDef,
            gateSnapshot = snapshot,
            signalSnapshot = signalSnapshot,
            riskSnapshot = riskSnapshot,
            role = AttemptRole.BACKTEST,
            originalAttemptId = UUID.randomUUID(),
            executionMode = TradeExecutionMode.PAPER
        )
    }

    @Test
    fun `test risk denial - order size exceeds limit`() {
        val riskSnapshot = RiskSnapshot(
            maxOrderSize = 1.0, // Limit is 1.0, signal size is 10.0
            maxNotional = 10000.0,
            maxOpenPositions = 5,
            strategyRiskCap = 5000.0,
            currentOpenPositions = 0,
            currentStrategyNotional = 0.0,
            originalStatus = DecisionResult.Undecided
        )
        val attempt = createAttempt(riskSnapshot)

        // Directly test decision engine for BACKTEST role
        val decision = GuardedDecisionEngine.decide(attempt, GateSignals(), com.jqlh.lee.app.domain.util.DeterministicTimeProvider(0L)).finalResult

        assertTrue(decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.RISK_DENIED, (decision as DecisionResult.Blocked).reason)
        assertTrue((decision as DecisionResult.Blocked).message.contains("exceeds limit"))
    }

    @Test
    fun `test risk denial - max positions reached`() {
        val riskSnapshot = RiskSnapshot(
            maxOrderSize = 100.0,
            maxNotional = 10000.0,
            maxOpenPositions = 2,
            strategyRiskCap = 5000.0,
            currentOpenPositions = 2, // Already at limit
            currentStrategyNotional = 0.0,
            originalStatus = DecisionResult.Undecided
        )
        val attempt = createAttempt(riskSnapshot)

        // Directly test decision engine for BACKTEST role
        val decision = GuardedDecisionEngine.decide(attempt, GateSignals(), com.jqlh.lee.app.domain.util.DeterministicTimeProvider(0L)).finalResult

        assertTrue(decision is DecisionResult.Blocked)
        assertEquals(BlockedReason.RISK_DENIED, (decision as DecisionResult.Blocked).reason)
        assertTrue((decision as DecisionResult.Blocked).message.contains("reached limit"))
    }

    @Test
    fun `test risk denial logic consistency`() {
        val riskSnapshot = RiskSnapshot(
            maxOrderSize = 1.0,
            maxNotional = 10000.0,
            maxOpenPositions = 5,
            strategyRiskCap = 5000.0,
            currentOpenPositions = 0,
            currentStrategyNotional = 0.0,
            originalStatus = DecisionResult.Undecided
        )
        val attempt = createAttempt(riskSnapshot)

        // 第一次判定
        val decision1 = GuardedDecisionEngine.decide(attempt, GateSignals(), com.jqlh.lee.app.domain.util.DeterministicTimeProvider(0L)).finalResult

        // 第二次判定 (相同 attempt)
        val decision2 = GuardedDecisionEngine.decide(attempt, GateSignals(), com.jqlh.lee.app.domain.util.DeterministicTimeProvider(0L)).finalResult

        assertEquals(decision1, decision2)
        assertTrue(decision1 is DecisionResult.Blocked)
    }
}
