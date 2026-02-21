package com.jqlh.lee.app.domain.auth

/**
 * An extension of ApiCredentialProvider that allows for saving credentials.
 * This separates the read-only and read-write capabilities for better security and interface segregation.
 */
interface MutableApiCredentialProvider : ApiCredentialProvider {
    /**
     * Saves the API credentials.
     *
     * @param apiKey The API key.
     * @param secretKey The secret key.
     * @param passphrase The passphrase for the API key.
     */
    fun save(apiKey: String, secretKey: String, passphrase: String)
}
