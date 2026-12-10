package io.legado.app.core.a2.bbox2

/**
 * 包围盒内核画像只读快照：盒轮次、点集规模、退化盒计数、交并调用与三态分桶。
 *
 * 为什么用不可变快照：计数在排版 / 地图链路持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param boxRounds 建盒 / 入盒总轮次
 * @param pointCount 纳入包围盒统计的点总数
 * @param degenerateCount 退化盒出现次数
 * @param intersectionCalls 求交调用次数
 * @param unionCalls 求并调用次数
 * @param assumedCount 严格在内的命中次数
 * @param clampedCount 贴边命中次数
 * @param invalidCount 退化盒 / 盒外命中次数
 */
data class BBox2Stats2(
    val boxRounds: Long,
    val pointCount: Long,
    val degenerateCount: Long,
    val intersectionCalls: Long,
    val unionCalls: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: BBox2Stats2 = BBox2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：盒与命中结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；盒运算归 [BBox2]，命中裁剪归 [BBox2Clip2]。
 */
class BBox2Stats2Recorder {

    private var boxRounds = 0L
    private var pointCount = 0L
    private var degenerate = 0L
    private var intersectionCalls = 0L
    private var unionCalls = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    /** 上报一个盒；退化盒单独累计。 */
    fun recordBox(box: BBox2) {
        boxRounds++
        if (box.isDegenerate) degenerate++
    }

    /** 上报纳入包围盒统计的点条数。 */
    fun recordPoints(count: Int) {
        pointCount += count
    }

    /** 上报一次求交调用；是否有交另行对账。 */
    fun recordIntersection() {
        intersectionCalls++
    }

    /** 上报一次求并调用。 */
    fun recordUnion() {
        unionCalls++
    }

    /** 上报一次命中回执，按三态分别入账。 */
    fun recordProbe(outcome: BBox2ProbeOutcome2) {
        when (outcome.probe) {
            BBox2Probe2.ASSUMED -> assumed++
            BBox2Probe2.CLAMPED -> clamped++
            BBox2Probe2.INVALID -> invalid++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): BBox2Stats2 =
        BBox2Stats2(
            boxRounds = boxRounds,
            pointCount = pointCount,
            degenerateCount = degenerate,
            intersectionCalls = intersectionCalls,
            unionCalls = unionCalls,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
