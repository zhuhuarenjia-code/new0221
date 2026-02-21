package com.jqlh.lee.app.util

import com.jqlh.lee.app.BuildConfig

/**
 * 调试配置。
 */
object DebugConfig {
    /**
     * 指令 5.1.V1：临时许可证绕过，用于验证风险关卡。
     * 仅在 DEBUG 模式下允许开启。
     */
    const val ALLOW_RISK_TESTING = true // 设置为 true 以启用绕过

    /**
     * 判断是否启用风险测试（许可证绕过）。
     */
    fun isLicenseBypassEnabled(): Boolean {
        // 只有在 DEBUG 编译且标志位为 true 时才生效
        return BuildConfig.DEBUG && ALLOW_RISK_TESTING
    }
}
