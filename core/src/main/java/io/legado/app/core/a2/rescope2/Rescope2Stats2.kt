package io.legado.app.core.a2.rescope2

/**
 * rescope2 统计画像只读快照：归并轮次、区间 / 段 / 空洞计数与三态分桶。
 *
 * 为什么用不可变快照：归并链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param intervalCount 累计入账原始区间数
 * @param mergedCount 累计归并后覆盖段数
 * @param gapCount 累计识别空洞段数
 * @param invalidCount 累计反向非法区间数
 * @param zeroCount 累计钳制剔除零长区间数
 * @param assumedCount 累计端点相接推定并入次数
 * @param assumedBucket 推定态结果数
 * @param clampedBucket 钳制态结果数
 * @param invalidBucket 非法态结果数
 */
data class Rescope2Stats2(
    val rounds: Int,
    val intervalCount: Int,
    val mergedCount: Int,
    val gapCount: Int,
    val invalidCount: Int,
    val zeroCount: Int,
    val assumedCount: Int,
    val assumedBucket: Int,
    val clampedBucket: Int,
    val invalidBucket: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Rescope2Stats2 = Rescope2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：归并回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；归并 / 空洞 / 单调性校验归 [RescopeKernel2]。
 */
class Rescope2Stats2Recorder {

    private var rounds = 0
    private var intervals = 0
    private var merged = 0
    private var gaps = 0
    private var invalid = 0
    private var zero = 0
    private var assumed = 0
    private var assumedBucket = 0
    private var clampedBucket = 0
    private var invalidBucket = 0

    private fun bump(mark: Rescope2Probe2) {
        when (mark) {
            Rescope2Probe2.ASSUMED -> assumedBucket++
            Rescope2Probe2.CLAMPED -> clampedBucket++
            Rescope2Probe2.INVALID -> invalidBucket++
            Rescope2Probe2.PLAIN -> Unit
        }
    }

    /** 上报一次归并回执；[rawSize] 为原始入账区间数。 */
    fun recordResult(result: Rescope2Result2, rawSize: Int) {
        rounds++
        intervals += rawSize
        merged += result.merged.size
        gaps += result.gaps.size
        invalid += result.invalid.size
        zero += result.zeroCount
        assumed += result.assumedCount
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Rescope2Stats2 = Rescope2Stats2(
        rounds = rounds,
        intervalCount = intervals,
        mergedCount = merged,
        gapCount = gaps,
        invalidCount = invalid,
        zeroCount = zero,
        assumedCount = assumed,
        assumedBucket = assumedBucket,
        clampedBucket = clampedBucket,
        invalidBucket = invalidBucket,
    )
}
