package com.jqlh.lee.app.network.okx

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.jqlh.lee.app.data.settings.ProxyConfig
import com.jqlh.lee.app.data.settings.UserSettingsRepository
import com.jqlh.lee.app.network.NetworkCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class OkxRestClient(
    private val settingsRepository: UserSettingsRepository
) {

    companion object {
        private const val TAG = "OkxRestClient"
    }

    suspend fun testConnectivity(overrideProxy: ProxyConfig? = null): Result<Long> {
        val proxyConfig = overrideProxy ?: settingsRepository.getProxy()

        Log.d(TAG, "[CONNECTIVITY] TEST START")
        Log.d(TAG, "[CONNECTIVITY] proxyEnabled=${proxyConfig.enabled}")
        Log.d(TAG, "[CONNECTIVITY] proxyType=${proxyConfig.type}")
        Log.d(TAG, "[CONNECTIVITY] host=${proxyConfig.host}")
        Log.d(TAG, "[CONNECTIVITY] port=${proxyConfig.port}")

        return withContext(Dispatchers.IO) {
            try {
                val start = System.currentTimeMillis()

                val request = Request.Builder()
                    .url("https://www.okx.com/api/v5/public/time")
                    .get()
                    .build()

                // NetworkCore.createClient(proxyConfig) uses 5s timeouts for connect and read
                val testClient = NetworkCore.createClient(proxyConfig)

                testClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val reason = "HTTP ${response.code}"
                        Log.e(TAG, "[CONNECTIVITY] FAILED reason=$reason")
                        return@withContext Result.failure(Exception(reason))
                    }

                    val latency = System.currentTimeMillis() - start
                    Log.d(TAG, "[CONNECTIVITY] SUCCESS latency=$latency ms")
                    Result.success(latency)
                }
            } catch (e: Exception) {
                val reason = e.message ?: e.toString()
                Log.e(TAG, "[CONNECTIVITY] FAILED reason=$reason", e)
                Result.failure(Exception(reason, e))
            }
        }
    }

    private suspend fun fetchServerTime(client: OkHttpClient): String {
        val request = Request.Builder()
            .url("https://www.okx.com/api/v5/public/time")
            .get()
            .build()

        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw Exception("Failed to fetch server time: ${response.code}")
                val body = response.body?.string() ?: throw Exception("Empty server time body")

                val json = JsonParser.parseString(body).asJsonObject
                val data = json.getAsJsonArray("data")
                val ts = data.get(0).asJsonObject.get("ts").asString

                val instant = Instant.ofEpochMilli(ts.toLong())
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
                    .withZone(ZoneOffset.UTC)
                    .format(instant)
            }
        }
    }

    suspend fun getAccountBalance(): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                val proxy = settingsRepository.getProxy()
                val api = settingsRepository.getApiConfig()

                val client = NetworkCore.createClient(proxy)

                // Use OKX server time for the signature to avoid local clock drift issues
                val timestamp = fetchServerTime(client)

                val path = "/api/v5/account/balance"

                val sign = OkxSigner.sign(
                    timestamp,
                    "GET",
                    path,
                    null,
                    api.secretKey
                )

                Log.d(TAG, "[PRIVATE] timestamp=$timestamp")
                Log.d(TAG, "[PRIVATE] path=$path")
                Log.d(TAG, "[PRIVATE] sign=$sign")

                val builder = Request.Builder()
                    .url("https://www.okx.com$path")
                    .get()
                    .addHeader("OK-ACCESS-KEY", api.apiKey)
                    .addHeader("OK-ACCESS-SIGN", sign)
                    .addHeader("OK-ACCESS-TIMESTAMP", timestamp)
                    .addHeader("OK-ACCESS-PASSPHRASE", api.passphrase)

                if (api.isSimulated) {
                    builder.addHeader("x-simulated-trading", "1")
                }

                val request = builder.build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: ""

                    Log.d(TAG, "[PRIVATE] responseCode=${response.code}")
                    Log.d(TAG, "[PRIVATE] responseBody=$body")

                    if (response.isSuccessful) {
                        Result.success(body)
                    } else {
                        Result.failure(Exception("HTTP ${response.code}: $body"))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "[PRIVATE] ERROR", e)
                Result.failure(e)
            }
        }
    }
}
