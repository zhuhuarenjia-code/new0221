package com.jqlh.lee.app.domain.license

/**
 * 一个本地的、用于测试和开发的 `LicenseManager` 实现。
 *
 * 职责：
 * - 允许手动设置和返回一个特定的授权状态。
 *
 * 用途：
 * - 在单元测试中，用于模拟不同的授权场景。
 * - 在开发阶段，用于在没有真实授权服务器的情况下，打通需要授权检查的调用链。
 */
class LocalLicenseManager(
    private var status: LicenseStatus = LicenseStatus.FREE
) : LicenseManager {

    /**
     * 获取当前设置的授权状态。
     */
    override fun getStatus(): LicenseStatus {
        return status
    }

    /**
     * 手动设置授权状态，主要用于测试。
     */
    fun setStatus(newStatus: LicenseStatus) {
        this.status = newStatus
    }
}
