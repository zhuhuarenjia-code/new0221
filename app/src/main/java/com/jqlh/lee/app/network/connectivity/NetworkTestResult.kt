package com.jqlh.lee.app.network.connectivity

data class NetworkTestResult(
    val success: Boolean,
    val latencyMs: Long?,
    val errorMessage: String? = null
)
