package com.jqlh.lee.app.domain.executor

import android.util.Log
import com.jqlh.lee.app.domain.auth.ApiCredentialProvider
import com.jqlh.lee.app.domain.model.OkxOrderRequest
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.model.TradeSignal
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * 用于对接 OKX 交易所的 `TradeExecutor` 实现。
 */
class OkxTradeExecutor(
    private val credentialProvider: ApiCredentialProvider,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
) : TradeExecutor {

    private val TAG = "OkxTradeExecutor"

    override fun execute(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        val signal = attempt.signal
        val side = when (signal.side) {
            StrategySignal.LONG -> "buy"
            StrategySignal.SHORT -> "sell"
            else -> return ExecutionResult.Denied("Signal does not require execution: ${signal.side}")
        }

        val apiKey = credentialProvider.getApiKey() ?: ""
        val secretKey = credentialProvider.getSecretKey() ?: ""
        val passphrase = credentialProvider.getPassphrase() ?: ""

        val orderRequest = OkxOrderRequest(
            instId = signal.symbol,
            tdMode = "cross",
            side = side,
            ordType = "market",
            sz = signal.size
        )

        val maskedKey = if (apiKey.length > 6) apiKey.take(6) + "..." else "******"
        Log.i(TAG, "[OKX EXECUTOR] Attempt: ${attempt.id}, Signal: $signal, ApiKey: $maskedKey")
        Log.d(TAG, "Mapped Order: $orderRequest")

        return ExecutionResult.Allowed("OKX (Action Only)")
    }

    override fun executeAndVerify(attempt: ExecutionAttempt, role: AttemptRole): ExecutionResult {
        return execute(attempt, role)
    }

    fun awaitAndShutdown(timeout: Long = 10, unit: TimeUnit = TimeUnit.SECONDS) {
        executor.shutdown()
        try {
            if (!executor.awaitTermination(timeout, unit)) {
                executor.shutdownNow()
            }
        } catch (e: InterruptedException) {
            executor.shutdownNow()
        }
    }
}
