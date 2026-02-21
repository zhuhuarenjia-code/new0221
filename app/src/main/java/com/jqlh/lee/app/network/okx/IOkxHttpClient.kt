package com.jqlh.lee.app.network.okx

import com.jqlh.lee.app.domain.auth.ApiCredential

/**
 * OKX HTTP 客户端接口。
 */
interface IOkxHttpClient {
    fun verifyConnection(credential: ApiCredential): String
}
