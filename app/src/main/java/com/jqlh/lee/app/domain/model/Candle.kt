package com.jqlh.lee.app.domain.model

/**
 * 标准 Candle 数据结构 (Domain 级)。
 *
 * 规则：
 * 1. openTime 严格单调递增。
 * 2. 同一 openTime 只能存在一根。
 * 3. isFinal=false 的 candle 只能是最后一根。
 * 4. 一旦 isFinal=true，历史 candle 永不允许被修改。
 */
data class Candle(
    val openTime: Long,      // 毫秒时间戳，对齐 timeframe 起点
    val closeTime: Long,     // openTime + timeframe
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val isFinal: Boolean     // true = 已收盘，false = 正在形成
)
