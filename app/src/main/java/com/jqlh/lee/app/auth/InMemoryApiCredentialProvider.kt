package com.jqlh.lee.app.auth

import com.jqlh.lee.app.domain.auth.MutableApiCredentialProvider

/**
 * An in-memory implementation of [MutableApiCredentialProvider].
 *
 * This class stores API credentials in memory and is intended for temporary,
 * non-persistent storage within the application's lifecycle. It is not secure
 * for production use where credentials need to be persisted safely.
 */
class InMemoryApiCredentialProvider : MutableApiCredentialProvider {

    private var apiKey: String? = null
    private var secretKey: String? = null
    private var passphrase: String? = null

    @Synchronized
    override fun save(apiKey: String, secretKey: String, passphrase: String) {
        this.apiKey = apiKey
        this.secretKey = secretKey
        this.passphrase = passphrase
    }

    @Synchronized
    override fun getApiKey(): String? {
        return apiKey
    }

    @Synchronized
    override fun getSecretKey(): String? {
        return secretKey
    }

    @Synchronized
    override fun getPassphrase(): String? {
        return passphrase
    }

    @Synchronized
    override fun getCredential(): com.jqlh.lee.app.domain.auth.ApiCredential? {
        return super.getCredential()
    }
}
