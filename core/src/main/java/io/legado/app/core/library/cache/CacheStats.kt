package io.legado.app.core.library.cache

/**
 * 缓存统计快照：命中、未命中、淘汰三项计数（monoid，可分片归并）。
 *
 * 代数口径与 [LibraryCounters] 一致：逐分量 Long 加法，满足结合律与交换律；
 * [merge] 不改两侧入参，[ZERO] 为单位元。
 *
 * @param hits 命中次数
 * @param misses 未命中次数
 * @param evictions 累计淘汰条目数
 */
data class CacheStats(
    val hits: Long,
    val misses: Long,
    val evictions: Long,
) {

    /**
     * 命中率：命中 / (命中 + 未命中)。
     *
     * 不许出 NaN：未命中为 0 时（含全 0 空统计）直接返回 1f；分母为 0 不做除法，
     * 避免 0/0 在浮点下得到 NaN 污染上层展示。
     */
    fun hitRate(): Float {
        val total = hits + misses
        if (total == 0L || misses == 0L) return 1f
        return hits.toFloat() / total.toFloat()
    }

    /** 与另一组统计逐分量相加，返回新统计；两侧入参均不被修改。 */
    fun merge(other: CacheStats): CacheStats =
        CacheStats(
            hits = hits + other.hits,
            misses = misses + other.misses,
            evictions = evictions + other.evictions,
        )

    companion object {
        /** 统计单位元：空清单 / 初始化起算点。 */
        val ZERO: CacheStats = CacheStats(0L, 0L, 0L)
    }
}
