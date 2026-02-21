package com.jqlh.lee.app.domain.auth

/**
 * 一个纯粹的数据容器，用于持有 API 鉴权所需的信息。
 *
 * 这个类不包含任何逻辑，仅用于在 `ApiCredentialProvider` 和其使用者之间传递凭据。
 *
 * @property apiKey API Key.
 * @property secretKey API Secret.
 * @property passphrase API Passphrase.
 */
data class ApiCredential(
    val apiKey: String,
    val secretKey: String,
    val passphrase: String
) {
    /**
     * 生成凭证的指纹。
     * 用于确保 API 验证结果与当前的物理凭证一致。
     */
    fun fingerprint(): String {
        return "$apiKey|$secretKey|$passphrase".hashCode().toString()
    }
}
