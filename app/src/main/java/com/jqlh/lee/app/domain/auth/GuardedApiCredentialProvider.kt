package com.jqlh.lee.app.domain.auth

import android.util.Log

/**
 * A decorator for `ApiCredentialProvider` that logs credential access.
 *
 * This decorator provides a hook for monitoring when credentials are accessed.
 * The actual security enforcement is handled by the `GuardedTradeExecutor`.
 *
 * @param delegate The wrapped `ApiCredentialProvider` instance.
 */
class GuardedApiCredentialProvider(
    private val delegate: ApiCredentialProvider
) : ApiCredentialProvider {

    private val TAG = "GuardedApiCredentialProvider"

    override fun getApiKey(): String? {
        Log.d(TAG, "Accessing API Key")
        return delegate.getApiKey()
    }

    override fun getSecretKey(): String? {
        Log.d(TAG, "Accessing Secret Key")
        return delegate.getSecretKey()
    }

    override fun getPassphrase(): String? {
        Log.d(TAG, "Accessing Passphrase")
        return delegate.getPassphrase()
    }
}
