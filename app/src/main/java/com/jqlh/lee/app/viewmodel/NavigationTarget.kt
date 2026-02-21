package com.jqlh.lee.app.viewmodel

/**
 * 导航目标枚举。
 * 指令 7.3-C: 用于在主界面切换不同功能模块。
 */
enum class NavigationTarget {
    /**
     * 实盘交易。
     */
    REAL,

    /**
     * 模拟实盘。
     */
    PAPER,

    /**
     * 数据回测。
     */
    BACKTEST,

    /**
     * 个人中心。
     */
    PROFILE
}
