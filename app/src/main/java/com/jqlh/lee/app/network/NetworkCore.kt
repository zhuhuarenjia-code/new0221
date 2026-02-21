package com.jqlh.lee.app.network

import com.jqlh.lee.app.data.settings.ProxyConfig
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.concurrent.TimeUnit

object NetworkCore {

    fun createClient(proxyConfig: ProxyConfig): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)

        if (proxyConfig.enabled) {
            val proxy = Proxy(
                Proxy.Type.SOCKS,
                InetSocketAddress(proxyConfig.host, proxyConfig.port)
            )
            builder.proxy(proxy)

            if (!proxyConfig.username.isNullOrBlank()) {
                val authenticator = object : java.net.Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication {
                        return PasswordAuthentication(
                            proxyConfig.username,
                            proxyConfig.password?.toCharArray()
                        )
                    }
                }
                java.net.Authenticator.setDefault(authenticator)
            }
        }

        return builder.build()
    }
}
