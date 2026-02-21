package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.engine.StrategyRunner
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.domain.strategy.TradingStrategy
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ReplayConsistencyTest {

    private class AlwaysBuyStrategy : TradingStrategy {
        private var candleCount = 0
        override fun onKlines(candles: List<Candle>): StrategySignal? {
            candleCount += candles.size
            return when (candleCount) {
                1 -> StrategySignal.LONG
                10 -> StrategySignal.CLOSE
                else -> StrategySignal.HOLD
            }
        }
    }

    private class PriceInjectingHistoryRepository(
        private val delegate: InMemoryExecutionHistoryRepository
    ) : ExecutionHistoryRepository by delegate {
        private var priceCounter = 100.0
        override fun addRecord(record: ExecutionRecord) {
            val recordWithPrice = if (record.status == ExecutionStatus.EXECUTED) {
                val p = priceCounter
                priceCounter += 10.0
                record.copy(price = p, executionPrice = p)
            } else {
                record
            }
            delegate.addRecord(recordWithPrice)
        }
    }

    private fun createEngine(historyRepo: ExecutionHistoryRepository): ExecutionReplayEngine {
        val engine = ExecutionReplayEngine(
            strategy = AlwaysBuyStrategy(),
            delegateProvider = { NoOpTradeExecutor() },
            guard = com.jqlh.lee.app.domain.guard.SimpleExecutionGuard(com.jqlh.lee.app.domain.license.LocalLicenseManager()),
            licenseManager = com.jqlh.lee.app.domain.license.LocalLicenseManager(),
            safetyGate = DefaultTradeSafetyGate(),
            humanConfirmationGate = HumanConfirmationGate(DefaultHumanConfirmationStore()),
            apiVerificationRepository = DefaultApiVerificationStateRepository().apply {
                setRecord(ApiVerificationRecord(ApiVerificationState.VERIFIED, "MOCK_HASH"))
            },
            confirmationStore = DefaultHumanConfirmationStore(),
            historyRepository = historyRepo,
            journalRepository = InMemoryExecutionJournalRepository(),
            symbol = "BTC-USDT",
            size = "1"
        )

        // Ensure BACKTEST role for fact generation
        try {
            val runnerField = ExecutionReplayEngine::class.java.getDeclaredField("strategyRunner")
            runnerField.isAccessible = true
            val runner = runnerField.get(engine) as StrategyRunner

            val roleField = StrategyRunner::class.java.getDeclaredField("role")
            roleField.isAccessible = true
            roleField.set(runner, AttemptRole.BACKTEST)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return engine
    }

    private data class ReplayRunResult(
        val records: List<ExecutionRecord>,
        val stats: StatisticsSnapshot
    )

    @Test
    fun `test deterministic replay consistency 3 runs`() {
        // 1. Setup identical input
        val candles = (1..10).map { i ->
            Candle(
                openTime = i * 60000L,
                closeTime = (i + 1) * 60000L,
                open = 100.0 + i,
                high = 110.0 + i,
                low = 90.0 + i,
                close = 105.0 + i,
                volume = 1000.0,
                isFinal = true
            )
        }

        // 2. Perform 3 independent runs
        val runs = (1..3).map { runIndex ->
            val repo = PriceInjectingHistoryRepository(InMemoryExecutionHistoryRepository())
            val engine = createEngine(repo)
            engine.runReplay(candles)
            val records = repo.getAllRecords()
            val stats = StatisticsCalculator.calculate(records, 10000.0)
            ReplayRunResult(records, stats)
        }

        // 3. Pairwise comparison
        for (i in 0 until runs.size - 1) {
            val runA = runs[i]
            val runB = runs[i + 1]

            try {
                // Record count
                assertEquals("Records count mismatch between run ${i+1} and ${i+2}", runA.records.size, runB.records.size)

                // Execution side sequence and prices
                runA.records.zip(runB.records).forEachIndexed { index, pair ->
                    val (recA, recB) = pair
                    assertEquals("Signal type mismatch at index $index", recA.signalType, recB.signalType)
                    assertEquals("Price mismatch at index $index", recA.price, recB.price, 1e-6)
                    assertEquals("Execution price mismatch at index $index", recA.executionPrice ?: 0.0, recB.executionPrice ?: 0.0, 1e-6)
                }

                // Stats
                assertEquals("Net PnL mismatch between run ${i+1} and ${i+2}", runA.stats.totalPnL, runB.stats.totalPnL, 1e-6)
                assertEquals("Trade count mismatch between run ${i+1} and ${i+2}", runA.stats.totalTrades, runB.stats.totalTrades)
                assertEquals("Win rate mismatch between run ${i+1} and ${i+2}", runA.stats.winRate, runB.stats.winRate, 1e-6)
                assertEquals("Max drawdown mismatch between run ${i+1} and ${i+2}", runA.stats.maxDrawdown, runB.stats.maxDrawdown, 1e-6)
                assertEquals("Max consecutive wins mismatch between run ${i+1} and ${i+2}", runA.stats.maxConsecutiveWins, runB.stats.maxConsecutiveWins)
                assertEquals("Max consecutive losses mismatch between run ${i+1} and ${i+2}", runA.stats.maxConsecutiveLosses, runB.stats.maxConsecutiveLosses)

            } catch (e: Throwable) {
                printDetailedDiff(i + 1, i + 2, runA, runB)
                throw e
            }
        }
    }

    private fun printDetailedDiff(idxA: Int, idxB: Int, runA: ReplayRunResult, runB: ReplayRunResult) {
        println("=== DETERMINISTIC REPLAY DIFF DETECTED BETWEEN RUN $idxA AND RUN $idxB ===")
        println("Run $idxA Stats: ${runA.stats}")
        println("Run $idxB Stats: ${runB.stats}")

        println("--- Records Diff ---")
        val maxSize = maxOf(runA.records.size, runB.records.size)
        for (i in 0 until maxSize) {
            val rA = runA.records.getOrNull(i)
            val rB = runB.records.getOrNull(i)
            if (rA != rB) {
                println("Index $i:")
                println("  Run $idxA: $rA")
                println("  Run $idxB: $rB")
            }
        }
        println("==========================================")
    }
}
