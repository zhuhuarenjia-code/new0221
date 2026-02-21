package com.jqlh.lee.app.data.settings

data class ProxyConfig(
    val enabled: Boolean = false,
    val type: ProxyType = ProxyType.SOCKS5,
    val host: String = "",
    val port: Int = 0,
    val username: String = "",
    val password: String = ""
)
