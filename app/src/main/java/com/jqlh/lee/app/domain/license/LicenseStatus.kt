package com.jqlh.lee.app.domain.license

/**
 * 表示授权状态的枚举。
 *
 * @property isActive 标识该状态是否为有效的、激活的授权。
 *                  这是判断核心功能是否可用的主要依据。
 */
enum class LicenseStatus(val isActive: Boolean) {
    /**
     * 未授权或试用状态。
     * 在此状态下，核心交易功能应被限制。
     */
    FREE(false),

    /**
     * 月度授权。
     */
    MONTH(true),

    /**
     * 季度授权。
     */
    QUARTER(true),

    /**
     * 半年授权。
     */
    HALF_YEAR(true),

    /**
     * 年度授权。
     */
    YEAR(true),

    /**
     * 授权已过期。
     * 核心交易功能应被限制。
     */
    EXPIRED(false)
}
