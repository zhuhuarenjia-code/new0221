package com.jqlh.lee.app.data.settings

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.jqlh.lee.app.util.GsonUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext

class UserSettingsRepository(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPreferences = EncryptedSharedPreferences.create(
        context,
        "user_settings_secure",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val gson = GsonUtils.gson
    private val SETTINGS_KEY = "full_user_settings_json"
    private val KEY_ENGINE_ACTIVE = "engine_runtime_active"

    private val _configResetSignal = MutableSharedFlow<Unit>(replay = 0)
    val configResetSignal = _configResetSignal.asSharedFlow()

    suspend fun getSettings(): UserSettings = withContext(Dispatchers.IO) {
        val json = sharedPreferences.getString(SETTINGS_KEY, null)
        if (json.isNullOrEmpty()) {
            UserSettings()
        } else {
            try {
                gson.fromJson(json, UserSettings::class.java) ?: UserSettings()
            } catch (e: Exception) {
                UserSettings()
            }
        }
    }

    suspend fun saveOkxConfig(config: OkxApiConfig) = withContext(Dispatchers.IO) {
        val currentSettings = getSettings()
        val updatedSettings = currentSettings.copy(okxApi = config)
        saveSettings(updatedSettings)
    }

    suspend fun saveProxyConfig(config: ProxyConfig) = withContext(Dispatchers.IO) {
        val currentSettings = getSettings()
        val updatedSettings = currentSettings.copy(proxy = config)
        saveSettings(updatedSettings)
    }

    suspend fun getProxy(): ProxyConfig = getSettings().proxy

    suspend fun getApiConfig(): OkxApiConfig = getSettings().okxApi

    private fun saveSettings(settings: UserSettings) {
        val json = gson.toJson(settings)
        sharedPreferences.edit().apply {
            putString(SETTINGS_KEY, json)
            apply()
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        sharedPreferences.edit().clear().apply()
        _configResetSignal.emit(Unit)
        android.util.Log.i("ConfigRepository", "[CONFIG] RESET COMPLETED")
    }

    fun isEngineRunning(): Boolean {
        return sharedPreferences.getBoolean(KEY_ENGINE_ACTIVE, false)
    }

    fun setEngineRunning(active: Boolean) {
        sharedPreferences.edit().putBoolean(KEY_ENGINE_ACTIVE, active).apply()
    }
}
