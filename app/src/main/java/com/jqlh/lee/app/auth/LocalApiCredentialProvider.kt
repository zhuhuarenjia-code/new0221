package com.jqlh.lee.app.auth

import com.jqlh.lee.app.domain.auth.ApiCredentialProvider

/**
 * `ApiCredentialProvider` 的一个本地占位实现。
 *
 * 职责：
 * - 始终返回硬编码的占位符。
 *
 * 用途：
 * - 在开发和测试阶段，作为“真实”凭证提供者的替代品。
 */
class LocalApiCredentialProvider : ApiCredentialProvider {
    override fun getApiKey(): String = "PLACEHOLDER_API_KEY"
    override fun getSecretKey(): String = "PLACEHOLDER_SECRET_KEY"
    override fun getPassphrase(): String = "PLACEHOLDER_PASSPHRASE"
}
