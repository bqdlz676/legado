package io.legado.app.core.a2.lru2

/**
 * 置换策略画像只读快照。
 *
 * 为什么用不可变快照：访问序与计数在缓存链路持续变动，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，命中率与淘汰对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param accessCount 访问总次数（命中 + 未命中）
 * @param hitCount 命中次数
 * @param missCount 未命中次数
 * @param evictCount 累计淘汰条目数
 * @param resizeCount 容量重排次数
 * @param assumedCount 空缓存基线条数
 * @param clampedCount 容量越界钳制条数
 * @param invalidCount 非法键条数
 */
data class LruStats2(
    val rounds: Int,
    val accessCount: Int,
    val hitCount: Int,
    val missCount: Int,
    val evictCount: Int,
    val resizeCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: LruStats2 = LruStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 命中率：无请求记 0，不除零；分母不含淘汰事件。 */
    val hitRate: Double
        get() = if (accessCount == 0) 0.0 else hitCount.toDouble() / accessCount
}

/** 可变累加器：访问 / 淘汰 / 重排回执就地上报，取 [snapshot] 冻结一帧；本层只计数，队列归 [Replacement2]。 */
class LruStats2Recorder {

    private var rounds = 0
    private var hits = 0
    private var misses = 0
    private var evictions = 0
    private var resizes = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次访问；hit 区分命中 / 未命中，mark 记三态。 */
    fun recordAccess(hit: Boolean, mark: Mark2) {
        rounds++
        if (hit) hits++ else misses++
        bucket(mark)
    }

    /** 上报一批淘汰条目。 */
    fun recordEvict(count: Int) {
        rounds++
        evictions += count
    }

    /** 上报一次容量重排；三态就地上账。 */
    fun recordResize(mark: Mark2) {
        rounds++
        resizes++
        bucket(mark)
    }

    private fun bucket(mark: Mark2) {
        when (mark) {
            Mark2.ASSUMED -> assumed++
            Mark2.CLAMPED -> clamped++
            Mark2.INVALID -> invalid++
            Mark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): LruStats2 = LruStats2(
        rounds = rounds,
        accessCount = hits + misses,
        hitCount = hits,
        missCount = misses,
        evictCount = evictions,
        resizeCount = resizes,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
