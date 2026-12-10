package io.legado.app.core.a2.bloom2

/**
 * 布隆内核画像只读快照。
 *
 * 为什么用不可变快照：位图与计数在过滤链路持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，命中率与误判对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param addCount 入账条目次数
 * @param probeCount 查询次数
 * @param probableProbes 判为「可能在」的查询次数
 * @param assumedCount 空布隆基线条数
 * @param clampedCount 参数越界钳制条数
 * @param invalidCount 非法条目条数
 */
data class BloomStats2(
    val rounds: Int,
    val addCount: Int,
    val probeCount: Int,
    val probableProbes: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: BloomStats2 = BloomStats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：设计 / 入账 / 查询回执就地上报，取 [snapshot] 冻结一帧；本层只计数，位图归 [BloomFilter2]。 */
class BloomStats2Recorder {

    private var rounds = 0
    private var adds = 0
    private var probes = 0
    private var probables = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次参数设计；三态就地上账。 */
    fun recordDesign(mark: Mark2) {
        rounds++
        bucket(mark)
    }

    /** 上报一次入账；PLAIN 正常入账，INVALID 为空白条目留痕。 */
    fun recordAdd(mark: Mark2) {
        rounds++
        adds++
        bucket(mark)
    }

    /** 上报一次查询；PROBABLE 计入假阳性候选分母。 */
    fun recordProbe(probe: Probe2) {
        rounds++
        probes++
        if (probe == Probe2.PROBABLE) probables++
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
    fun snapshot(): BloomStats2 = BloomStats2(
        rounds = rounds,
        addCount = adds,
        probeCount = probes,
        probableProbes = probables,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
