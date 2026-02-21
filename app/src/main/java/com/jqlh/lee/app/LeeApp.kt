package com.jqlh.lee.app

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.util.Log
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import com.jqlh.lee.app.domain.engine.EngineRecoveryManager
import com.jqlh.lee.app.domain.engine.EngineRuntimeState
import com.jqlh.lee.app.domain.executor.FileExecutionHistoryRepository
import com.jqlh.lee.app.domain.executor.FileExecutionJournalRepository
import com.jqlh.lee.app.data.settings.UserSettingsRepository
import com.jqlh.lee.app.domain.executor.ExecutionHistoryRepository
import com.jqlh.lee.app.domain.executor.ExecutionJournalRepository
import com.jqlh.lee.app.runtime.EngineRuntimeController

class LeeApp : Application() {

    lateinit var historyRepository: ExecutionHistoryRepository
    lateinit var journalRepository: ExecutionJournalRepository
    lateinit var userSettingsRepository: UserSettingsRepository
    lateinit var recoveryManager: EngineRecoveryManager
    var restoredState: EngineRuntimeState? = null

    override fun onCreate() {
        super.onCreate()
        instance = this

        Log.i("ProcessGuard", "Process started. PID=${android.os.Process.myPid()}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activityManager = getSystemService(ActivityManager::class.java)
            val reasons = activityManager.getHistoricalProcessExitReasons(
                packageName,
                0,
                5
            )
            reasons.forEach {
                Log.i("ProcessGuard", "Exit reason: ${it.reason}, description: ${it.description}")
            }
        }

        val storageDir = filesDir
        historyRepository = FileExecutionHistoryRepository(storageDir)
        journalRepository = FileExecutionJournalRepository(storageDir)
        userSettingsRepository = UserSettingsRepository(this)

        // 🎯 激活引擎恢复机制
        recoveryManager = EngineRecoveryManager(journalRepository, historyRepository, storageDir)
        restoredState = recoveryManager.restore()

        // Initialize Runtime Controller
        EngineRuntimeController.init(this)

        // Phase S6.3: Startup Consistency Logging
        MainScope().launch {
            val settings = userSettingsRepository.getSettings()
            val apiConfigured = settings.okxApi.apiKey.isNotEmpty() && settings.okxApi.secretKey.isNotEmpty()
            Log.i("LeeApp", "[CONFIG] proxyEnabled=${settings.proxy.enabled}")
            Log.i("LeeApp", "[CONFIG] apiConfigured=$apiConfigured")
        }

        // Phase 8.5.4: Survival & Recovery Auto-Restart
        if (EngineRuntimeController.isEngineRunning.value) {
            Log.i("LeeApp", "Auto-restarting EngineRuntimeService as it was running")
            EngineRuntimeController.start(this)
        }
    }

    companion object {
        lateinit var instance: LeeApp
            private set
    }
}
