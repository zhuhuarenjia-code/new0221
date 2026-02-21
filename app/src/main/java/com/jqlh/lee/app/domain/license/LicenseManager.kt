package com.jqlh.lee.app.domain.license

/**
 * 授权管理器接口。
 *
 * 职责：
 * - 提供当前的授权状态。
 *
 * 设计约束：
 * - 这是一个纯粹的 domain 层接口，不依赖任何 Android SDK 或外部服务（如网络、数据库）。
 * - 它不关心授权是如何获得的（例如，通过支付、服务器验证等）。
 * - 它的实现可以是本地的、基于服务器的，或者是其他任何形式。
 */
interface LicenseManager {
    /**
     * 获取当前的授权状态。
     *
     * @return 当前的 [LicenseStatus]。
     */
    fun getStatus(): LicenseStatus
}
