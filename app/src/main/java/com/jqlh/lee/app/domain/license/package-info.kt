/**
 * domain.license 包：定义了与授权、许可证和功能限制相关的核心接口和模型。
 *
 * 核心职责：
 * 1. 定义授权状态 (`LicenseStatus`)。
 * 2. 提供一个统一的授权检查接口 (`LicenseManager`)。
 *
 * 架构约束：
 * - **纯净性**：此包中的所有代码都不能依赖于 Android SDK 或任何外部框架。
 * - **抽象性**：接口 (`LicenseManager`) 不关心授权的具体来源（例如，是来自服务器、本地购买记录还是其他方式）。
 * - **依赖关系**：此包是 domain 层的核心部分，可以被其他 domain 包（如 `engine`）依赖。它不能反向依赖 `engine` 或 `strategy`。
 */
package com.jqlh.lee.app.domain.license
