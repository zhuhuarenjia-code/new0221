package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.engine.KlineSeries
import com.jqlh.lee.app.domain.engine.StrategyRunner
import com.jqlh.lee.app.domain.strategy.TradingStrategy
import com.jqlh.lee.app.domain.util.DeterministicTimeProvider
import com.jqlh.lee.app.domain.util.TimeProvider
import java.util.UUID

/**
 * 重放结果。
 */
data class ReplayResult(
    val attemptId: UUID,
    val decision: DecisionResult,
    val isDeterministic: Boolean,
    val blockedReason: BlockedReason? = null
)

/**
 * REPLAY ENGINE INTEGRITY FROZEN - PHASE 8.2
 * Replay must follow the exact same execution path as live execution via StrategyRunner.
 */
class ExecutionReplayEngine(
    private val strategy: TradingStrategy,
    private val delegateProvider: () -> TradeExecutor,
    private val guard: com.jqlh.lee.app.domain.guard.ExecutionGuard,
    private val licenseManager: com.jqlh.lee.app.domain.license.LocalLicenseManager,
    private val safetyGate: FinalTradeSafetyGate,
    private val humanConfirmationGate: HumanConfirmationGate,
    private val apiVerificationRepository: ApiVerificationStateRepository,
    private val confirmationStore: HumanConfirmationStore,
    private val historyRepository: ExecutionHistoryRepository,
    private val journalRepository: ExecutionJournalRepository,
    private val symbol: String,
    private val size: String,
    private val leverage: Int? = null
) {
    private val deterministicTimeProvider = DeterministicTimeProvider(0L)

    private val sandboxedExecutor = GuardedTradeExecutor(
        delegateProvider = delegateProvider,
        guard = guard,
        licenseManager = licenseManager,
        safetyGate = safetyGate,
        humanConfirmationGate = humanConfirmationGate,
        apiVerificationRepository = apiVerificationRepository,
        confirmationStore = confirmationStore,
        historyRepository = historyRepository,
        journalRepository = journalRepository,
        timeProvider = deterministicTimeProvider
    )

    private val klineSeries = KlineSeries()

    private val strategyRunner = StrategyRunner(
        strategy = strategy,
        klineSeries = klineSeries,
        tradeExecutor = sandboxedExecutor,
        timeProvider = deterministicTimeProvider,
        symbol = symbol,
        size = size,
        leverage = leverage,
        role = AttemptRole.REPLAY
    )

    /**
     * 指令 8.2: 兼容旧测试的简化构造函数（仅限内部/测试使用）。
     */
    constructor() : this(
        strategy = com.jqlh.lee.app.domain.strategy.impl.EmaCrossStrategy(com.jqlh.lee.app.domain.model.EmaCrossParams(12, 26)),
        delegateProvider = { NoOpTradeExecutor() },
        guard = com.jqlh.lee.app.domain.guard.SimpleExecutionGuard(com.jqlh.lee.app.domain.license.LocalLicenseManager()),
        licenseManager = com.jqlh.lee.app.domain.license.LocalLicenseManager(),
        safetyGate = DefaultTradeSafetyGate(),
        humanConfirmationGate = HumanConfirmationGate(DefaultHumanConfirmationStore()),
        apiVerificationRepository = DefaultApiVerificationStateRepository(),
        confirmationStore = DefaultHumanConfirmationStore(),
        historyRepository = InMemoryExecutionHistoryRepository(),
        journalRepository = InMemoryExecutionJournalRepository(),
        symbol = "BTC-USDT",
        size = "1"
    )

    /**
     * 对一份给定的历史K线数据，执行一次完整的策略重放。
     * @param candles 一份历史K线数据，必须按时间戳升序排列。
     */
    fun runReplay(candles: List<com.jqlh.lee.app.domain.model.Candle>) {
        for (candle in candles) {
            klineSeries.addOrUpdate(candle)
            val serverTime = candle.openTime
            deterministicTimeProvider.setTime(serverTime)
            strategyRunner.run(serverTime)
        }
    }

    /**
     * 指令 8.2: 单点重放也必须经过 StrategyRunner。
     * 保持 replay 名称以兼容旧测试。
     */
    fun replay(
        attempt: ExecutionAttempt,
        originalStatus: ExecutionStatus,
        confirmationToken: HumanConfirmationToken? = null,
        safetyDecision: GateDecision = GateDecision.ALLOW
    ): ReplayResult {
        deterministicTimeProvider.setTime(attempt.gateSnapshot.timestamp)

        // 核心：强制通过 runner 转发
        strategyRunner.executeExisting(attempt, AttemptRole.REPLAY)

        // 结果判定逻辑保持不变，但执行路径已统一
        val decision = GuardedDecisionEngine.decide(
            attempt = attempt,
            signals = GateSignals(
                safetyDecision = safetyDecision,
                confirmationToken = confirmationToken
            ),
            timeProvider = deterministicTimeProvider
        )

        val currentStatus = when (decision.finalResult) {
            is DecisionResult.Allowed -> ExecutionStatus.EXECUTED
            is DecisionResult.Blocked -> ExecutionStatus.DENIED_HARD_GATE
            is DecisionResult.NeedConfirmation -> ExecutionStatus.CONFIRMATION_REQUIRED
            else -> ExecutionStatus.FAILED
        }

        return ReplayResult(
            attemptId = attempt.id,
            decision = decision.finalResult,
            isDeterministic = (currentStatus == originalStatus),
            blockedReason = if (currentStatus != originalStatus) BlockedReason.REPLAY_NOT_DETERMINISTIC else null
        )
    }

    /**
     * 内部支持：允许预置原始记录以支持单点重放审计。
     */
    fun seedRecord(record: ExecutionRecord) {
        historyRepository.addRecord(record)
    }
}
