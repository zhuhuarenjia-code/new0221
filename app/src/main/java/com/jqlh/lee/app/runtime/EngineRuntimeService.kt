package com.jqlh.lee.app.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.provider.Settings
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.jqlh.lee.app.LeeApp
import com.jqlh.lee.app.R
import com.jqlh.lee.app.ui.MainActivity
import com.jqlh.lee.app.domain.engine.EngineRecoveryManager
import com.jqlh.lee.app.domain.engine.EngineRuntimeState
import kotlinx.coroutines.*

class EngineRuntimeService : Service() {

    private val TAG = "EngineRuntimeService"
    private val CHANNEL_ID = "engine_runtime_channel"
    private val NOTIFICATION_ID = 1001

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var engineState: EngineRuntimeState? = null
    private val marketDataConnector = EngineMarketDataConnector(serviceScope)

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "EngineRuntimeService created")

        // Channel status detection
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = manager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                Log.e(TAG, "Notification channel disabled by user")
            }
        }

        // Log to confirm auto-restart logic
        if (LeeApp.instance.restoredState != null) {
            Log.i(TAG, "EngineRuntimeService started from process restore")
        }

        createNotificationChannel()
        Log.i("EngineRuntimeService", "About to call startForeground")
        startForeground(NOTIFICATION_ID, createNotification("Engine Initializing...", "Restoring state"))
        Log.i("EngineRuntimeService", "startForeground completed")

        serviceScope.launch {
            try {
                val app = LeeApp.instance
                val recoveryManager = app.recoveryManager
                engineState = recoveryManager.restore()

                Log.i(TAG, "Engine state restored. Equity: ${engineState?.accountEquity}")

                // Update notification
                updateNotification("Engine Running", "Strategy active")

                // WebSocket subscription placeholder
                startMarketDataSubscription()

                // Periodic Heartbeat
                startHeartbeat()

            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize engine runtime", e)
                updateNotification("Engine Error", "Failed to restore state")
            }
        }
    }

    private fun startMarketDataSubscription() {
        Log.i(TAG, "Starting WebSocket market data subscription")
        marketDataConnector.connect()
    }

    private fun startHeartbeat() {
        serviceScope.launch {
            while (isActive) {
                Log.i("EngineHeartbeat", "alive")
                delay(15000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand received")

        Log.i(TAG, "Rebinding foreground notification")
        val notification = createNotification("Engine Running", "Restoring active state")
        startForeground(NOTIFICATION_ID, notification)
        Log.i(TAG, "startForeground rebind executed")

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "EngineRuntimeService destroyed")
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Trading Engine Runtime"
            val descriptionText = "Ensures continuous execution of trading strategies"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
    }

    private fun createNotification(title: String, text: String): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Use default icon
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }

        return builder.build()
    }

    private fun updateNotification(title: String, text: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, createNotification(title, text))
    }
}
