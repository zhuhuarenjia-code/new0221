package com.jqlh.lee.app.domain.auth

interface ApiCredentialProvider {
    fun getApiKey(): String?
    fun getSecretKey(): String?
    fun getPassphrase(): String?

    /**
     * 获取一份当前的凭证快照（保证原子性）。
     */
    fun getCredential(): ApiCredential? {
        val key = getApiKey()
        val secret = getSecretKey()
        val pass = getPassphrase()
        return if (key == null || secret == null || pass == null) null
        else ApiCredential(key, secret, pass)
    }

    /**
     * 获取当前持有凭证的指纹。
     */
    fun getCurrentFingerprint(): String {
        return getCredential()?.fingerprint() ?: "NONE"
    }
}
