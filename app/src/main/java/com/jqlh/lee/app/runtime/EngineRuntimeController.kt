package com.jqlh.lee.app.runtime

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

import com.jqlh.lee.app.LeeApp

object EngineRuntimeController {

    private val TAG = "EngineRuntimeController"

    private val _isEngineRunning = MutableStateFlow(false)
    val isEngineRunning = _isEngineRunning.asStateFlow()

    fun init(context: Context) {
        val repo = (context.applicationContext as LeeApp).userSettingsRepository
        _isEngineRunning.value = repo.isEngineRunning()
    }

    fun start(context: Context) {
        Log.i(TAG, "Starting EngineRuntimeService")
        val intent = Intent(context, EngineRuntimeService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        setEngineActive(context, true)
    }

    fun stop(context: Context) {
        Log.i(TAG, "Stopping EngineRuntimeService")
        val intent = Intent(context, EngineRuntimeService::class.java)
        context.stopService(intent)
        setEngineActive(context, false)
    }

    private fun setEngineActive(context: Context, active: Boolean) {
        val repo = (context.applicationContext as LeeApp).userSettingsRepository
        repo.setEngineRunning(active)
        _isEngineRunning.value = active
    }
}
