package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import com.jqlh.lee.app.domain.strategy.StrategyFactory
import com.jqlh.lee.app.util.DebugConfig
import org.junit.Assert.*
import org.junit.Test
import java.util.*

class RiskGateValidationTest {

    @Test
    fun `test license bypass when ALLOW_RISK_TESTING is enabled`() {
        // Assume DebugConfig.ALLOW_RISK_TESTING is true and we are in a debug-like environment for this test.
        // Since BuildConfig.DEBUG is usually false in unit tests unless configured,
        // we might need to be careful. But our DebugConfig.isLicenseBypassEnabled() uses BuildConfig.DEBUG.

        // Let's create an attempt with EXPIRED license
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "0.1", 10)
        val strategyDef = StrategyFactory.createNew("TEST", null, EmaCrossParams(12, 26))
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.EXPIRED, // Expired license
            requiresHumanConfirmation = false,
            frozen = false
        )

        val attempt = ExecutionAttempt(
            id = UUID.randomUUID(),
            signal = signal,
            strategyDefinition = strategyDef,
            gateSnapshot = snapshot,
            signalSnapshot = SignalSnapshot.fromTradeSignal(signal),
            riskSnapshot = RiskSnapshot(
                maxOrderSize = 1.0,
                maxNotional = 10000.0,
                maxOpenPositions = 5,
                strategyRiskCap = 5000.0,
                currentOpenPositions = 0,
                currentStrategyNotional = 0.0
            )
        )

        val decision = GuardedDecisionEngine.decide(attempt, GateSignals()).finalResult

        // If bypass is working, it should PASS license and reach Risk/Allowed (since Risk is valid here)
        if (DebugConfig.ALLOW_RISK_TESTING && isDebugTest()) {
             assertTrue("Expected Allowed or NeedConfirmation because license is bypassed, but got $decision",
                 decision is DecisionResult.Allowed || decision is DecisionResult.NeedConfirmation)
        } else {
             assertTrue("Expected Blocked(LICENSE_EXPIRED), but got $decision",
                 decision is DecisionResult.Blocked && decision.reason == BlockedReason.LICENSE_EXPIRED)
        }
    }

    @Test(expected = IllegalStateException::class)
    fun `test risk evaluation crash when snapshot is frozen`() {
        val signal = TradeSignal("BTC-USDT", StrategySignal.LONG, "0.1", 10)
        val snapshot = GateSnapshot(
            apiState = ApiVerificationState.VERIFIED,
            licenseStatus = LicenseStatus.YEAR,
            frozen = true,
            id = UUID.randomUUID()
        )

        val riskSnapshot = RiskSnapshot(
            maxOrderSize = 1.0,
            maxNotional = 10000.0,
            maxOpenPositions = 5,
            strategyRiskCap = 5000.0,
            currentOpenPositions = 0,
            currentStrategyNotional = 0.0
        )

        // This should trigger the error() call in RiskGateEvaluator
        RiskGateEvaluator.evaluate(signal, riskSnapshot, snapshot)
    }

    private fun isDebugTest(): Boolean {
        // In standard JUnit tests, BuildConfig.DEBUG is usually false.
        // Our check is BuildConfig.DEBUG && ALLOW_RISK_TESTING.
        return try {
            val clazz = Class.forName("com.jqlh.lee.app.BuildConfig")
            val field = clazz.getField("DEBUG")
            field.getBoolean(null)
        } catch (e: Exception) {
            false
        }
    }
}
