/**
 * service:
 * 职责：处理需要后台运行的任务，例如使用 Foreground Service 保持交易引擎的持续运行。
 * 禁止：
 * - 包含任何 UI 元素或复杂的业务逻辑（应委托给 domain 层）。
 */
package com.jqlh.lee.app.service
