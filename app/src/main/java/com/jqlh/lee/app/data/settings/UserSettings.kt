package com.jqlh.lee.app.data.settings

data class UserSettings(
    val okxApi: OkxApiConfig = OkxApiConfig(),
    val proxy: ProxyConfig = ProxyConfig()
)
