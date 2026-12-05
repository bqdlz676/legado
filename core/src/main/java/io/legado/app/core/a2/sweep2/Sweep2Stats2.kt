package io.legado.app.core.a2.sweep2

/**
 * sweep2 统计画像只读快照：扫描轮次、事件 / 点 / 峰值 / 着色计数与三态分桶。
 *
 * 为什么用不可变快照：扫描链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param intervalCount 累计入账原始区间数
 * @param eventCount 累计事件数
 * @param pointCount 累计去重事件点数
 * @param peakDepthSum 累计峰值并发深度之和
 * @param minColorsMax 累计观测到的最多颜色数
 * @param zeroCount 累计钳制零长区间数
 * @param invalidCount 累计反向非法区间数
 * @param assumedBucket 推定态结果数（峰值并列）
 * @param clampedBucket 钳制态结果数（零长）
 * @param invalidBucket 非法态结果数（反向 / 空输入）
 */
data class Sweep2Stats2(
    val rounds: Int,
    val intervalCount: Int,
    val eventCount: Int,
    val pointCount: Int,
    val peakDepthSum: Int,
    val minColorsMax: Int,
    val zeroCount: Int,
    val invalidCount: Int,
    val assumedBucket: Int,
    val clampedBucket: Int,
    val invalidBucket: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Sweep2Stats2 = Sweep2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：扫描回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；事件排序 / 峰值 / 贪心着色归 [SweepKernel2]。
 */
class Sweep2Stats2Recorder {

    private var rounds = 0
    private var intervals = 0
    private var events = 0
    private var points = 0
    private var peakDepthSum = 0
    private var minColorsMax = 0
    private var zero = 0
    private var invalid = 0
    private var assumedBucket = 0
    private var clampedBucket = 0
    private var invalidBucket = 0

    private fun bump(mark: Sweep2Probe2) {
        when (mark) {
            Sweep2Probe2.ASSUMED -> assumedBucket++
            Sweep2Probe2.CLAMPED -> clampedBucket++
            Sweep2Probe2.INVALID -> invalidBucket++
            Sweep2Probe2.PLAIN -> Unit
        }
    }

    /** 上报一次扫描回执；[rawSize] 为原始入账区间数。 */
    fun recordResult(result: Sweep2Result2, rawSize: Int) {
        rounds++
        intervals += rawSize
        events += result.events.size
        points += result.distinctPoints.size
        peakDepthSum += result.peak.depth
        minColorsMax = maxOf(minColorsMax, result.coloring.minColors)
        zero += result.zeroCount
        invalid += result.invalid.size
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Sweep2Stats2 = Sweep2Stats2(
        rounds = rounds,
        intervalCount = intervals,
        eventCount = events,
        pointCount = points,
        peakDepthSum = peakDepthSum,
        minColorsMax = minColorsMax,
        zeroCount = zero,
        invalidCount = invalid,
        assumedBucket = assumedBucket,
        clampedBucket = clampedBucket,
        invalidBucket = invalidBucket,
    )
}
