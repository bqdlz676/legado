package io.legado.app.core.a2.cache2

/**
 * 缓存计数只读快照：命中 / 未命中 / 淘汰 / 缺键命中四项。
 * 为什么用不可变快照：计数在访问序里持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，命中率与对账基于同一帧数字。
 */
data class CacheStats(
    val hits: Long,
    val misses: Long,
    val evictions: Long,
    val partialKeyHits: Long,
) {

    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段；新建缓存先以此为底。 */
        val Empty: CacheStats = CacheStats(0, 0, 0, 0)
    }

    /** 累计请求数 = 命中 + 未命中；淘汰是旁路事件，不计入请求分母。 */
    val requests: Long get() = hits + misses

    /** 命中率：无请求时记 0，不除零；分母不含淘汰，避免把驱逐误当成访问。 */
    val hitRate: Double
        get() = if (requests == 0L) 0.0 else hits.toDouble() / requests

    /** 缺键命中占比：上层据此判断键不全的支路是否被滥用。 */
    val partialRatio: Double
        get() = if (requests == 0L) 0.0 else partialKeyHits.toDouble() / requests
}
