package com.jqlh.lee.app.network.okx

import android.util.Base64
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic

class OkxSignerTest {

    @Test
    fun testSign() {
        val timestamp = "2023-10-27T10:34:20.000Z"
        val method = "GET"
        val requestPath = "/api/v5/account/balance"
        val secretKey = "test-secret"

        val mockBase64: MockedStatic<Base64> = mockStatic(Base64::class.java)
        mockBase64.`when`<String> {
            Base64.encodeToString(any(ByteArray::class.java), anyInt())
        }.thenReturn("mocked-signature")

        try {
            val signature = OkxSigner.sign(timestamp, method, requestPath, null, secretKey)
            assertNotNull(signature)
            println("Generated Signature: $signature")
        } finally {
            mockBase64.close()
        }
    }
}
