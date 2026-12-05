package io.legado.app.core.a2.dictbox2

/**
 * 词典装载内核画像只读快照。
 *
 * 为什么用不可变快照：装载与查找在缓存回填过程中持续读写字段，直接暴露可变字段会
 * 让上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（装载与查找合计）
 * @param buildOps 装载次数
 * @param lookupOps 查找次数
 * @param bucketCount 累计桶数
 * @param hitCount 命中次数
 * @param missCount 未命中次数
 * @param assumedCount 空表 / 缺桶 / 未命中推定条数
 * @param clampedCount 规整钳制条数
 * @param invalidCount 非法条目条数
 */
data class Dictbox2Stats2(
    val rounds: Int,
    val buildOps: Int,
    val lookupOps: Int,
    val bucketCount: Int,
    val hitCount: Int,
    val missCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: Dictbox2Stats2 = Dictbox2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：装载 / 查找回执就地上报，取 [snapshot] 冻结一帧；本层只计数，装载查找归 [DictBoxLookup2]。 */
class Dictbox2Stats2Recorder {

    private var rounds = 0
    private var buildOps = 0
    private var lookupOps = 0
    private var bucketCount = 0
    private var hits = 0
    private var misses = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次装载；buckets 为本次分桶数。 */
    fun recordBuild(mark: DictboxMark2, buckets: Int) {
        rounds++; buildOps++; bucketCount += buckets; bucket(mark)
    }

    /** 上报一次查找；hit 标记是否命中。 */
    fun recordLookup(mark: DictboxMark2, hit: Boolean) {
        rounds++; lookupOps++; if (hit) hits++ else misses++; bucket(mark)
    }

    private fun bucket(mark: DictboxMark2) {
        when (mark) {
            DictboxMark2.ASSUMED -> assumed++
            DictboxMark2.CLAMPED -> clamped++
            DictboxMark2.INVALID -> invalid++
            DictboxMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dictbox2Stats2 = Dictbox2Stats2(
        rounds = rounds,
        buildOps = buildOps,
        lookupOps = lookupOps,
        bucketCount = bucketCount,
        hitCount = hits,
        missCount = misses,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
