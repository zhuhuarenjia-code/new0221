package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.util.KlineValidator

/**
 * K线序列的内存缓存容器 (已升级为 Candle 生命周期模型)。
 *
 * 职责：
 * 1. 维护一个按时间升序的 Candle 序列。
 * 2. 保证同一个 Key 的 Candle 只存在一份（去重）。
 * 3. 对外只暴露【已收盘】的 Candle 列表。
 *
 * 设计约束：
 * - 这是一个纯内存、纯规则的组件。
 * - 不引入任何线程/协程/Flow/LiveData等并发或响应式编程模型。
 * - 不处理网络或UI逻辑。
 */
class KlineSeries {

    /**
     * 内部存储结构，使用 Map 来实现基于 openTime 的高效去重。
     */
    private val candlesMap = mutableMapOf<Long, Candle>()

    /**
     * 添加一根新的 Candle 或更新一根已存在的 Candle。
     *
     * 规则 (Phase 7.4):
     * 1. 已 Final 的 Candle 永不允许修改。
     * 2. 只允许更新未 Final 的 Candle。
     */
    fun addOrUpdate(candle: Candle) {
        val existing = candlesMap[candle.openTime]

        if (existing != null && existing.isFinal) {
            // 历史数据禁止回写
            return
        }

        candlesMap[candle.openTime] = candle
    }

    /**
     * 获取当前所有【已收盘】的 Candle 序列。
     */
    fun getClosedKlines(serverTime: Long): List<Candle> {
        return candlesMap.values
            .filter { it.isFinal }
            .sortedBy { it.openTime }
    }
}
