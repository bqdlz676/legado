package io.legado.app.core.a2.radical2

/**
 * 部首笔画索引画像只读快照。
 *
 * @param lookups 单字查询上报次数
 * @param plainCount 表内命中（PLAIN）次数
 * @param assumedCount 表外兜底（ASSUMED）次数
 * @param clampedCount 区间下界越负钳制次数
 * @param invalidCount 非法输入 / 倒置区间次数
 * @param rangeQueries 区间查询上报轮次
 * @param unmatched 表内未落区间条目累计数
 * @param avgStrokes 表内命中条目平均笔画；无命中为 0.0
 */
data class RadicalStats2(
    val lookups: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val rangeQueries: Long,
    val unmatched: Long,
    val avgStrokes: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游对 null 快照拆字段。 */
        val Empty: RadicalStats2 = RadicalStats2(0, 0, 0, 0, 0, 0, 0, 0.0)

        /** 由累计计数与笔画和装配快照；表内命中为 0 时均值归零不除零。 */
        fun snapshot(
            lookups: Long,
            plain: Long,
            assumed: Long,
            clamped: Long,
            invalid: Long,
            rangeQueries: Long,
            unmatched: Long,
            strokeSum: Long,
        ): RadicalStats2 {
            val avg = if (plain <= 0) 0.0 else strokeSum.toDouble() / plain
            return RadicalStats2(
                lookups = lookups,
                plainCount = plain,
                assumedCount = assumed,
                clampedCount = clamped,
                invalidCount = invalid,
                rangeQueries = rangeQueries,
                unmatched = unmatched,
                avgStrokes = avg,
            )
        }
    }
}

/**
 * 可变累加器：查询支路与区间支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么区间未命中单列 unmatched：排障时要区分「表里没有这个字」与「字在表里但落不
 * 进查询区间」，两类原因修复路径不同，合并计数会把信号冲掉。
 */
class RadicalStats2Recorder {

    private var lookups = 0L
    private var plain = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var rangeQueries = 0L
    private var unmatched = 0L
    private var strokeSum = 0L

    /** 上报一次单字查询；按标记分流，PLAIN 条目计入笔画和。 */
    fun recordLookup(outcome: RadicalOutcome) {
        lookups++
        when (outcome.mark) {
            RadicalMark2.PLAIN -> { plain++; outcome.entry?.let { strokeSum += it.strokes } }
            RadicalMark2.ASSUMED -> assumed++
            RadicalMark2.CLAMPED -> clamped++
            RadicalMark2.INVALID -> invalid++
        }
    }

    /** 上报一轮区间查询；累计未落区间条目数。 */
    fun recordRange(result: RadicalRangeResult) {
        rangeQueries++
        unmatched += result.outOfRange.toLong()
        if (result.clamped) clamped++
        if (result.invalid) invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RadicalStats2 = RadicalStats2.snapshot(
        lookups = lookups,
        plain = plain,
        assumed = assumed,
        clamped = clamped,
        invalid = invalid,
        rangeQueries = rangeQueries,
        unmatched = unmatched,
        strokeSum = strokeSum,
    )
}
