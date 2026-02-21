package com.jqlh.lee.app.network.okx

import com.jqlh.lee.app.data.settings.ProxyConfig
import com.jqlh.lee.app.data.settings.ProxyType
import com.jqlh.lee.app.data.settings.UserSettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import java.net.ServerSocket

class OkxRestClientTest {

    @Mock
    private lateinit var repository: UserSettingsRepository

    private lateinit var client: OkxRestClient

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        client = OkxRestClient(repository)
    }

    @Test
    fun testConnectivity_Direct() = runBlocking {
        `when`(repository.getProxy()).thenReturn(ProxyConfig(enabled = false))

        val result = client.testConnectivity()

        if (result.isSuccess) {
            println("Direct Connectivity Success: ${result.getOrNull()}ms")
        } else {
            println("Direct Connectivity Failed (expected if no internet): ${result.exceptionOrNull()?.message}")
        }
        // Even if it fails due to no internet, it shouldn't crash
        assertNotNull(result)
    }

    @Test
    fun testConnectivity_InvalidProxy() = runBlocking {
        val invalidProxy = ProxyConfig(
            enabled = true,
            type = ProxyType.SOCKS5,
            host = "192.0.2.1", // Non-routable
            port = 80
        )
        `when`(repository.getProxy()).thenReturn(invalidProxy)

        val result = client.testConnectivity(invalidProxy)

        assertTrue("Should fail for invalid host", result.isFailure)
        println("Invalid Proxy Connectivity Failed as expected: ${result.exceptionOrNull()?.message}")
    }

    @Test
    fun testConnectivity_SocksError() = runBlocking {
        // Start a local server that doesn't speak SOCKS
        val server = ServerSocket(0)
        val port = server.localPort

        Thread {
            try {
                val socket = server.accept()
                // Send some garbage that is not a SOCKS reply
                socket.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".toByteArray())
                socket.close()
            } catch (e: Exception) {
            } finally {
                server.close()
            }
        }.start()

        val config = ProxyConfig(
            enabled = true,
            type = ProxyType.SOCKS5,
            host = "127.0.0.1",
            port = port
        )

        val result = client.testConnectivity(config)

        assertTrue("Should fail for malformed SOCKS reply", result.isFailure)
        assertNotNull("Error message should not be null", result.exceptionOrNull()?.message)
        println("SOCKS Error Result: ${result.exceptionOrNull()?.message}")
    }
}
