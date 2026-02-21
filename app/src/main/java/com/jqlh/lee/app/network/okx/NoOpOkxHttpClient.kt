package com.jqlh.lee.app.network.okx

import com.jqlh.lee.app.domain.auth.ApiCredential

/**
 * 无操作的 OKX 客户端实现。
 * 指令 4.3.3：Replay 使用 No-Op 实现。
 */
class NoOpOkxHttpClient : IOkxHttpClient {
    override fun verifyConnection(credential: ApiCredential): String {
        return "[NO-OP] Connection verification skipped."
    }
}
