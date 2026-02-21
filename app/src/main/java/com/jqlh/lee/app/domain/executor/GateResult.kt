package com.jqlh.lee.app.domain.executor

/**
 * 闸口判定结果。
 * 指令 5.4.2: 用于持久化闸口评估状态。
 */
enum class GateResult {
    ALLOW,
    DENY,
    SKIP,
    PENDING
}
