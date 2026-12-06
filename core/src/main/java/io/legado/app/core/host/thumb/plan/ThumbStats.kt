package io.legado.app.core.host.thumb.plan

/**
 * 缩略图缓存命中统计：命中 / 未命中 / 淘汰三类计数的内存快照。
 *
 * 为什么只计数不记明细：观测口径要轻，列表滑动时每帧都可能来请求；明细留日志层。
 * 计数只增不清零；需要归零由外层新建一件，不复用旧件（与一次性用完即弃的口径一致）。
 */
class ThumbStats {

    private var hits: Int = 0
    private var misses: Int = 0
    private var evictions: Int = 0

    /** 记一次命中：缓存里已有可用位图。 */
    fun recordHit() { hits += 1 }

    /** 记一次未命中：需要解码 / 拉取。 */
    fun recordMiss() { misses += 1 }

    /** 记一次淘汰：索引或磁盘上被挤掉一条。 */
    fun recordEvict() { evictions += 1 }

    /** 当前计数只读快照。 */
    fun snapshot(): Snapshot = Snapshot(hits = hits, misses = misses, evictions = evictions)

    /**
     * 计数快照（不可变）。
     *
     * @property hits 命中次数。
     * @property misses 未命中次数。
     * @property evictions 淘汰次数。
     */
    data class Snapshot(
        val hits: Int,
        val misses: Int,
        val evictions: Int,
    ) {
        /** 命中 + 未命中 = 全部查询次数。 */
        val requests: Int get() = hits + misses

        /** 命中率；无查询时记 0.0，不除零。 */
        val hitRate: Double
            get() = if (requests == 0) 0.0 else hits.toDouble() / requests
    }

    companion object {
        /** 空快照：三类计数皆 0。 */
        val Empty: Snapshot = Snapshot(hits = 0, misses = 0, evictions = 0)
    }
}
