/**
 * viewmodel:
 * 职责：作为 UI 的状态管理层，持有并暴露 UI 所需的状态。
 * 禁止：
 * - 实现具体的交易策略或复杂的业务规则。
 * - 直接访问网络或数据库（应通过 domain 层）。
 * - 包含任何 Android UI (Compose/View) 的 import。
 */
package com.jqlh.lee.app.viewmodel
