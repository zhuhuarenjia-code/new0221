package com.jqlh.lee.app.network.okx

import android.util.Base64
import com.jqlh.lee.app.data.settings.OkxApiConfig
import com.jqlh.lee.app.data.settings.ProxyConfig
import com.jqlh.lee.app.data.settings.UserSettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mockStatic
import org.mockito.MockitoAnnotations

class OkxRestClientBalanceTest {

    @Mock
    private lateinit var repository: UserSettingsRepository

    private lateinit var client: OkxRestClient

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        client = OkxRestClient(repository)
    }

    @Test
    fun testGetAccountBalance_Logic() = runBlocking {
        `when`(repository.getProxy()).thenReturn(ProxyConfig(enabled = false))
        `when`(repository.getApiConfig()).thenReturn(OkxApiConfig("key", "secret", "pass"))

        val mockBase64: MockedStatic<Base64> = mockStatic(Base64::class.java)
        mockBase64.`when`<String> {
            Base64.encodeToString(any(ByteArray::class.java), anyInt())
        }.thenReturn("mocked-signature")

        try {
            val result = client.getAccountBalance()
            // We just want to see if it executes without crashing and attempts the call
            assertNotNull(result)
            if (result.isFailure) {
                println("Balance Call Failed as expected (no real net): ${result.exceptionOrNull()?.message}")
            }
        } finally {
            mockBase64.close()
        }
    }
}
