package com.jqlh.lee.app.domain.strategy

import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.StrategySignal

/**
 * 交易策略的统一接口。
 *
 * 强制规则：
 * 1. **确定性**: 策略必须是确定性的。对于任何给定的输入 `candles`，输出的 `StrategySignal` 必须永远相同。
 * 2. **无状态（针对外部环境）**: 策略实现不应依赖任何外部状态，如系统时间、网络请求或文件系统。
 * 3. **无副作用**: 策略的实现应该是纯粹的计算逻辑，不允许启动线程、异步任务或任何形式s延迟操作。
 * 4. **输入约束**: `onKlines` 方法的输入 `candles` 列表，保证只包含【已收盘】的 K 线（isFinal = true），并按时间升序排列。
 */
interface TradingStrategy {

    /**
     * 当有新的【已收盘】K线可以处理时，由 `StrategyRunner` 调用此方法。
     *
     * @param candles 一个或多个【新增的】已收盘 K 线列表，按时间戳升序排列。
     * @return 如果产生了交易信号，则返回一个 `StrategySignal`；如果没有，则返回 `null`。
     */
    fun onKlines(candles: List<Candle>): StrategySignal?
}
