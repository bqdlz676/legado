package io.legado.app.core.a2.window2

/**
 * window2 统计画像只读快照：布局 / 聚合计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：窗口在阅读统计链路持续落窗计数，直接暴露可变字段会让下游
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 回执入账轮次
 * @param layoutCount 布局批次次数
 * @param aggregateCount 聚合批次次数
 * @param bucketCount 计数桶总数
 * @param emptyBucketCount 补位空桶数
 * @param splitCount 跨零点切分条数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class Window2Stats2(
    val rounds: Int,
    val layoutCount: Int,
    val aggregateCount: Int,
    val bucketCount: Int,
    val emptyBucketCount: Int,
    val splitCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Window2Stats2 = Window2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：布局 / 聚合回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；落窗、对齐与空窗补位归 [WindowKernel2]。
 */
class Window2Stats2Recorder {

    private var rounds = 0
    private var layout = 0
    private var aggregate = 0
    private var bucket = 0
    private var empty = 0
    private var split = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: WindowMark2) {
        when (mark) {
            WindowMark2.ASSUMED -> assumed++
            WindowMark2.CLAMPED -> clamped++
            WindowMark2.INVALID -> invalid++
            WindowMark2.PLAIN -> Unit
        }
    }

    /** 上报一次布局回执。 */
    fun recordLayout(layoutResult: WindowLayout2) {
        rounds++; layout++; bump(layoutResult.mark)
    }

    /** 上报一次聚合回执；桶数与空桶分别入账。 */
    fun recordAggregate(result: WindowAggregate2) {
        rounds++; aggregate++
        bucket += result.buckets.size
        empty += result.paddedEmpty
        bump(result.mark)
    }

    /** 上报一次跨零点切分条数。 */
    fun recordSplit(segments: List<WindowSeg2>) {
        rounds++; split += segments.size
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Window2Stats2 =
        Window2Stats2(
            rounds = rounds,
            layoutCount = layout,
            aggregateCount = aggregate,
            bucketCount = bucket,
            emptyBucketCount = empty,
            splitCount = split,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
