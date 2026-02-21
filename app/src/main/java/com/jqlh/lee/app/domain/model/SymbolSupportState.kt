package com.jqlh.lee.app.domain.model

/**
 * 系统级行情支持状态。
 * 指令 Phase 7.4-final: 统一裁决规则。
 */
enum class SymbolSupportState {
    SUPPORTED,   // 全部满足：Registry存在 + Ticker支持 + Kline支持
    UNSUPPORTED  // 任意一个不满足
}
