package com.jqlh.lee.app.runtime

import android.util.Log
import kotlinx.coroutines.*
import kotlin.math.min
import kotlin.math.pow

class EngineMarketDataConnector(
    private val scope: CoroutineScope
) {
    private val TAG = "EngineMarketData"
    private var job: Job? = null

    fun connect() {
        job?.cancel()
        job = scope.launch {
            var attempt = 0
            while (isActive) {
                try {
                    Log.i(TAG, "Attempting to connect to market data (attempt ${attempt + 1})")
                    // Simulate connection logic
                    simulateWebSocketConnection()

                    // If we reach here, it means "connected"
                    Log.i(TAG, "Connected to market data")
                    attempt = 0

                    // Keep connection alive or wait for disconnection
                    awaitCancellation()
                } catch (e: Exception) {
                    val delayMs = calculateBackoff(attempt)
                    Log.w(TAG, "Connection failed, reconnecting in ${delayMs}ms", e)
                    delay(delayMs)
                    attempt++
                }
            }
        }
    }

    fun disconnect() {
        job?.cancel()
        job = null
        Log.i(TAG, "Disconnected from market data")
    }

    private suspend fun simulateWebSocketConnection() {
        // Mock connection work
        delay(1000)
        // Randomly fail to test reconnection logic
        if (java.util.Random().nextInt(10) < 2) {
            throw Exception("Mock connection failure")
        }
    }

    private fun calculateBackoff(attempt: Int): Long {
        val baseDelay = 1000L // 1s
        val maxDelay = 60000L // 60s
        val delay = baseDelay * (2.0.pow(attempt.toDouble())).toLong()
        return min(delay, maxDelay)
    }
}
