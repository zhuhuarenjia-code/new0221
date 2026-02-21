package com.jqlh.lee.app.domain.engine

import com.jqlh.lee.app.domain.model.Candle
import kotlinx.collections.immutable.*

/**
 * K 线缓冲区，解决 K 线生命周期管理核心问题。
 *
 * 强制规则：
 * 1. 禁止用 index / position / fallback 覆盖 candle。
 * 2. 禁止用 ticker.price 回写历史 candle。
 * 3. 历史 candle (isFinal=true) 永不允许被修改。
 * 4. 只允许更新“最后一根 && 非 final”的 candle。
 */
class KlineBuffer(
    val symbol: String,
    val timeframe: String
) {
    private var persistentList: PersistentList<Candle> = persistentListOf<Candle>()

    @Synchronized
    fun apply(batch: KlineBatch): ImmutableList<Candle> {
        if (batch.isSnapshot) {
            persistentList = batch.candles.toPersistentList()
            return persistentList
        }

        for (c in batch.candles) {
            val index = persistentList.indexOfFirst { it.openTime == c.openTime }

            if (index == -1) {
                // Append
                persistentList = persistentList.add(c)
            } else {
                val existing = persistentList[index]
                if (!existing.isFinal) {
                    persistentList = persistentList.set(index, c)
                }
            }
        }
        return persistentList
    }

    @Synchronized
    fun clear() {
        persistentList = persistentListOf()
    }

    /**
     * 获取最新的一根 Candle。
     */
    @Synchronized
    fun getLastCandle(): Candle? {
        return persistentList.lastOrNull()
    }
}
