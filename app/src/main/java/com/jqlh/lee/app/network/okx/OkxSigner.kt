package com.jqlh.lee.app.network.okx

import android.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object OkxSigner {

    fun sign(
        timestamp: String,
        method: String,
        requestPath: String,
        body: String?,
        secretKey: String
    ): String {

        val preHash = timestamp + method.uppercase() + requestPath + (body ?: "")

        val mac = Mac.getInstance("HmacSHA256")
        val secret = SecretKeySpec(secretKey.toByteArray(), "HmacSHA256")
        mac.init(secret)

        val hash = mac.doFinal(preHash.toByteArray())

        return Base64.encodeToString(hash, Base64.NO_WRAP)
    }
}
