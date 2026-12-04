package io.legado.app.core.host.layout2

/**
 * 排版测量层只读快照：测量总量、命中、淘汰、脏输入支路与命中率。
 *
 * @param measureCount 测量调用总次数
 * @param hitCount 缓存命中次数
 * @param evictedCount LRU 淘汰次数
 * @param invalidCount 脏输入（负宽等）次数
 * @param hitRate 命中率；零调用返 0.0，不除零
 */
data class LayoutStats(
    val measureCount: Long,
    val hitCount: Long,
    val evictedCount: Long,
    val invalidCount: Long,
    val hitRate: Double,
) {

    companion object {
        /** 空基线：四项归零、命中率 0.0，避免下游对 null 快照拆字段。 */
        val Empty: LayoutStats = LayoutStats(0, 0, 0, 0, 0.0)
    }
}

/** 可变累加器：测量与淘汰决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做决策。 */
class LayoutStatsRecorder {

    private var measures = 0L
    private var hits = 0L
    private var evicted = 0L
    private var invalids = 0L

    /** 登记一次测量；命中与脏输入分别计入支路。 */
    fun recordMeasure(hit: Boolean, invalid: Boolean) {
        measures++
        if (hit) hits++
        if (invalid) invalids++
    }

    /** 登记一次 LRU 淘汰。 */
    fun recordEvicted() {
        evicted++
    }

    /** 取当前计数只读快照；命中率按调用次数摊，零记录返 0.0。 */
    fun snapshot(): LayoutStats {
        val rate = if (measures == 0L) 0.0 else hits.toDouble() / measures
        return LayoutStats(measures, hits, evicted, invalids, rate)
    }
}
