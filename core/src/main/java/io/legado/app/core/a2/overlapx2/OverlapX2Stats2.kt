package io.legado.app.core.a2.overlapx2

/**
 * overlapx2 统计画像只读快照：分析轮次、区间 / 对 / 簇计数与三态分桶。
 *
 * 为什么用不可变快照：分析链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param intervalCount 累计入账原始区间数
 * @param pairCount 累计判定区间对数
 * @param clusterCount 累计连通簇数
 * @param invalidCount 累计反向非法区间数
 * @param zeroCount 累计钳制零长区间数
 * @param adjacentCount 累计端点相接相邻对数
 * @param assumedBucket 推定态结果数（相邻连通）
 * @param clampedBucket 钳制态结果数（零长）
 * @param invalidBucket 非法态结果数（反向 / 空输入）
 */
data class OverlapX2Stats2(
    val rounds: Int,
    val intervalCount: Int,
    val pairCount: Int,
    val clusterCount: Int,
    val invalidCount: Int,
    val zeroCount: Int,
    val adjacentCount: Int,
    val assumedBucket: Int,
    val clampedBucket: Int,
    val invalidBucket: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: OverlapX2Stats2 = OverlapX2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：分析回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；关系判定 / 重叠长度 / 簇划分归 [OverlapXKernel2]。
 */
class OverlapX2Stats2Recorder {

    private var rounds = 0
    private var intervals = 0
    private var pairs = 0
    private var clusters = 0
    private var invalid = 0
    private var zero = 0
    private var adjacent = 0
    private var assumedBucket = 0
    private var clampedBucket = 0
    private var invalidBucket = 0

    private fun bump(mark: OverlapX2Probe2) {
        when (mark) {
            OverlapX2Probe2.ASSUMED -> assumedBucket++
            OverlapX2Probe2.CLAMPED -> clampedBucket++
            OverlapX2Probe2.INVALID -> invalidBucket++
            OverlapX2Probe2.PLAIN -> Unit
        }
    }

    /** 上报一次分析回执；[rawSize] 为原始入账区间数。 */
    fun recordResult(result: OverlapX2Result2, rawSize: Int) {
        rounds++
        intervals += rawSize
        pairs += result.pairs.size
        clusters += result.clusters.size
        invalid += result.invalid.size
        zero += result.zeroCount
        adjacent += result.adjacentCount
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): OverlapX2Stats2 = OverlapX2Stats2(
        rounds = rounds,
        intervalCount = intervals,
        pairCount = pairs,
        clusterCount = clusters,
        invalidCount = invalid,
        zeroCount = zero,
        adjacentCount = adjacent,
        assumedBucket = assumedBucket,
        clampedBucket = clampedBucket,
        invalidBucket = invalidBucket,
    )
}
