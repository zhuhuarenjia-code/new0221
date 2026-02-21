package com.jqlh.lee.app.domain.guard

import com.jqlh.lee.app.domain.license.LicenseManager
import com.jqlh.lee.app.domain.license.LicenseStatus
import com.jqlh.lee.app.domain.model.StrategySignal

/**
 * 一个简单的、基于授权状态的 `ExecutionGuard` 实现。
 *
 * 规则：
 * - `HOLD` 信号永远允许通过。
 * - `YEAR` 授权允许所有信号通过。
 * - `FREE`、`EXPIRED` 或任何其他非 `YEAR` 授权，会拦截除 `HOLD` 之外的所有信号。
 *
 * @param licenseManager 用于获取当前授权状态的管理器。
 */
class SimpleExecutionGuard(
    private val licenseManager: LicenseManager
) : ExecutionGuard {

    override fun canExecute(signal: StrategySignal): Boolean {
        // HOLD 信号永远是安全的，允许执行。
        if (signal == StrategySignal.HOLD) {
            return true
        }

        // 根据授权状态决定是否放行。
        return when (licenseManager.getStatus()) {
            LicenseStatus.YEAR -> true
            else -> false // FREE, EXPIRED, and other non-YEAR statuses are blocked
        }
    }
}
