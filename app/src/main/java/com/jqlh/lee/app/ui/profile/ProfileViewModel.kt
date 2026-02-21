package com.jqlh.lee.app.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jqlh.lee.app.data.settings.OkxApiConfig
import com.jqlh.lee.app.data.settings.ProxyConfig
import com.jqlh.lee.app.data.settings.UserSettings
import com.jqlh.lee.app.data.settings.UserSettingsRepository
import com.jqlh.lee.app.network.connectivity.NetworkTestResult
import com.jqlh.lee.app.network.okx.OkxRestClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val settings: UserSettings = UserSettings(),
    val loading: Boolean = true,
    val snackbarMessage: String? = null,
    val testResult: NetworkTestResult? = null,
    val isTestingConnection: Boolean = false,
    val isTestingPrivateApi: Boolean = false,
    val privateApiResult: String? = null
)

class ProfileViewModel(
    private val repository: UserSettingsRepository
) : ViewModel() {

    var isTestingApi by mutableStateOf(false)
        private set

    private val okxRestClient = OkxRestClient(repository)

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        loadSettings()
    }

    fun loadSettings() {
        _uiState.update { it.copy(loading = true) }
        viewModelScope.launch {
            val currentSettings = repository.getSettings()
            _uiState.update {
                it.copy(
                    settings = currentSettings,
                    loading = false
                )
            }
        }
    }

    fun saveOkx(config: OkxApiConfig) {
        viewModelScope.launch {
            repository.saveOkxConfig(config)
            _uiState.update {
                it.copy(
                    settings = it.settings.copy(okxApi = config)
                )
            }
        }
    }

    fun saveProxy(config: ProxyConfig) {
        viewModelScope.launch {
            val currentEnabled = repository.getSettings().proxy.enabled
            val finalConfig = config.copy(enabled = currentEnabled)
            repository.saveProxyConfig(finalConfig)
            _uiState.update {
                it.copy(
                    settings = it.settings.copy(proxy = finalConfig)
                )
            }
        }
    }

    fun toggleProxyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val currentSettings = repository.getSettings()
            val updatedProxy = currentSettings.proxy.copy(enabled = enabled)
            repository.saveProxyConfig(updatedProxy)
            _uiState.update {
                it.copy(
                    settings = it.settings.copy(proxy = updatedProxy),
                    snackbarMessage = if (enabled) "代理已开启" else "代理已关闭"
                )
            }
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearAll()
            val freshSettings = repository.getSettings()
            _uiState.update {
                it.copy(
                    settings = freshSettings,
                    snackbarMessage = "数据已重置"
                )
            }
        }
    }

    fun snackbarMessageShown() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun testOkxApi() {
        viewModelScope.launch {
            isTestingApi = true
            val result = okxRestClient.getAccountBalance()
            isTestingApi = false

            val message = if (result.isSuccess) {
                "API 测试成功"
            } else {
                "API 测试失败: ${result.exceptionOrNull()?.message}"
            }
            _uiState.update { it.copy(snackbarMessage = message) }
        }
    }

    fun testConnection(config: ProxyConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, testResult = null) }
            val result = okxRestClient.testConnectivity(config)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    testResult = NetworkTestResult(
                        success = result.isSuccess,
                        latencyMs = result.getOrNull(),
                        errorMessage = result.exceptionOrNull()?.message
                    )
                )
            }
        }
    }

    fun testPrivateApi() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingPrivateApi = true, privateApiResult = null) }
            val result = okxRestClient.getAccountBalance()
            _uiState.update {
                it.copy(
                    isTestingPrivateApi = false,
                    privateApiResult = if (result.isSuccess) {
                        result.getOrNull()
                    } else {
                        "Error: ${result.exceptionOrNull()?.message}"
                    }
                )
            }
        }
    }

    fun resetTestResult() {
        _uiState.update { it.copy(testResult = null, privateApiResult = null) }
    }
}
