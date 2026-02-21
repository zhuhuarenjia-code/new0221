package com.jqlh.lee.app.debug

import android.content.Context
import android.util.Log
import com.jqlh.lee.app.LeeApp
import com.jqlh.lee.app.domain.engine.EngineSessionSnapshot
import com.jqlh.lee.app.domain.engine.EngineRuntimeState
import com.jqlh.lee.app.domain.engine.PositionState
import com.jqlh.lee.app.domain.model.PositionSide
import java.util.UUID

/**
 * Debug-only Mock openPosition 注入测试工具。
 * 🎯 用于验证进程死亡后的自动恢复逻辑。
 */
object DebugPositionInjector {

    @JvmStatic
    fun injectMockPosition(context: Context) {
        try {
            Log.i("DebugPositionInjector", "Injecting mock position...")

            val app = LeeApp.instance

            // 1. 构造一个假的 openPosition
            val mockPosition = PositionState(
                symbol = "ETH/USDT",
                side = PositionSide.LONG.name,
                quantity = 1.0,
                entryPrice = 2500.0,
                entryTime = System.currentTimeMillis(),
                rootAttemptId = UUID.randomUUID()
            )

            // 2. 获取当前 EngineState 并更新
            val state = app.restoredState ?: EngineRuntimeState(
                accountEquity = 10000.0,
                openPosition = null,
                processedAttemptIds = emptySet()
            )

            val updated = state.copy(
                openPosition = mockPosition
            )

            app.restoredState = updated

            // 3. 构造引擎会话快照
            val snapshot = EngineSessionSnapshot(
                lastProcessedCandleTime = 0L,
                accountEquity = updated.accountEquity,
                openPosition = updated.openPosition,
                pendingAttemptId = null,
                createdAt = System.currentTimeMillis()
            )

            // 4. 强制保存 snapshot (内部已包含 fsync 行为)
            app.recoveryManager.saveSnapshot(snapshot)

            Log.i("DebugPositionInjector", "Mock position injected and snapshot saved. PID=${android.os.Process.myPid()}")

        } catch (e: Exception) {
            Log.e("DebugPositionInjector", "Mock injection failed", e)
        }
    }
}
