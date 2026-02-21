package com.jqlh.lee.app.network.okx

import android.util.Base64
import android.util.Log
import com.jqlh.lee.app.domain.auth.ApiCredential
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.TlsVersion
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * OKX Network Module.
 * Complies with OKX Network Module Whitelist Specification v1.0.
 */
class OkxHttpClient : IOkxHttpClient {

    companion object {
        private const val TAG = "OkxHttpClient"
        private var serverTimeDelta: Long = 0L
        private var isTimeSynced: Boolean = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .connectionSpecs(listOf(
            ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                .tlsVersions(TlsVersion.TLS_1_2, TlsVersion.TLS_1_3)
                .build()
        ))
        .hostnameVerifier { hostname, session ->
            val defaultVerifier = javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier()
            val result = defaultVerifier.verify(hostname, session)
            Log.d(TAG, "[Debug] Hostname verification for $hostname: $result")
            result
        }
        .build()

    private val baseUrl = "https://www.okx.com"

    /**
     * Synchronize server time to comply with requirement 4.1.
     * Note: Exceptions are not caught here to avoid swallowing errors (Requirement 19.3).
     */
    private fun syncServerTime() {
        val request = Request.Builder()
            .url("$baseUrl${OkxEndpoint.PUBLIC_TIME.path}")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                val body = response.body?.string()
                if (body != null) {
                    val json = JSONObject(body)
                    val dataArray = json.getJSONArray("data")
                    if (dataArray.length() > 0) {
                        val serverTs = dataArray.getJSONObject(0).getString("ts").toLong()
                        val localTs = System.currentTimeMillis()
                        serverTimeDelta = serverTs - localTs
                        isTimeSynced = true
                        Log.i(TAG, "Server time synced. Delta: $serverTimeDelta ms")
                    }
                }
            } else {
                Log.e(TAG, "Server time sync failed with code: ${response.code}")
            }
        }
    }

    private fun getOkxTimestamp(): String {
        if (!isTimeSynced) {
            // Attempt sync. If it fails, it will throw, which is handled/logged by the caller.
            syncServerTime()
        }
        val adjustedDate = Date(System.currentTimeMillis() + serverTimeDelta)
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(adjustedDate)
    }

    /**
     * Verify connection and test signature.
     * Uses whitelisted path: /api/v5/account/config
     * Note: Exceptions are not caught here to avoid swallowing errors (Requirement 19.3).
     */
    override fun verifyConnection(credential: ApiCredential): String {
        val maskedKey = if (credential.apiKey.length > 6) credential.apiKey.take(6) + "..." else "******"
        Log.i(TAG, "Attempting connection verification for ApiKey: $maskedKey")

        val timestamp = getOkxTimestamp()
        val method = "GET"
        val endpoint = OkxEndpoint.ACCOUNT_CONFIG
        val requestPath = endpoint.path
        val body = ""
        val preHash = "$timestamp$method$requestPath$body"

        val signature = hmacSha256(credential.secretKey, preHash)

        val request = Request.Builder()
            .url("$baseUrl$requestPath")
            .get()
            .addHeader("OK-ACCESS-KEY", credential.apiKey)
            .addHeader("OK-ACCESS-SIGN", signature)
            .addHeader("OK-ACCESS-TIMESTAMP", timestamp)
            .addHeader("OK-ACCESS-PASSPHRASE", credential.passphrase)
            .addHeader("Content-Type", "application/json")
            .addHeader("x-simulated-trading", "1")
            .build()

        return client.newCall(request).execute().use { response ->
            val resBody = response.body?.string() ?: "Empty body"
            Log.d(TAG, "Response code: ${response.code}")
            "[OKX Response] Code: ${response.code}, Body: $resBody"
        }
    }

    private fun hmacSha256(secretKey: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKeySpec = SecretKeySpec(secretKey.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(secretKeySpec)
        val hmacBytes = mac.doFinal(message.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(hmacBytes, Base64.NO_WRAP)
    }
}
