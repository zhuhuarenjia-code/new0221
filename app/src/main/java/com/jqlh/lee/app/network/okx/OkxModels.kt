package com.jqlh.lee.app.network.okx

/**
 * OKX API Endpoint whitelist as per the specification.
 */
enum class OkxEndpoint(val path: String) {
    ACCOUNT_CONFIG("/api/v5/account/config"),
    PUBLIC_TIME("/api/v5/public/time")
}

/**
 * Data model for OKX Time API response.
 */
data class OkxTimeResponse(
    val code: String,
    val msg: String,
    val data: List<OkxTimeData>
)

data class OkxTimeData(
    val ts: String // Unix timestamp in milliseconds
)
