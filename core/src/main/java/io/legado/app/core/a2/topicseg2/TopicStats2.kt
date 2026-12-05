package io.legado.app.core.a2.topicseg2

/**
 * 主题分段画像只读快照：轮次 + 段 / 界 / 接受界 / 整段返回计数 + 三态分桶。
 *
 * 为什么用不可变快照：分段链路可能被上层反复调用，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每条回执计一轮）
 * @param segmentCount 累计主题段数
 * @param boundCount 累计候选段界条数
 * @param acceptedBoundCount 累计被接受段界条数
 * @param wholeReturnedCount 累计无显著段界整段返回轮次
 * @param assumedCount 推定态回执条数
 * @param clampedCount 钳制态回执条数
 * @param invalidCount 非法态回执条数
 */
data class TopicStats2(
    val rounds: Int,
    val segmentCount: Int,
    val boundCount: Int,
    val acceptedBoundCount: Int,
    val wholeReturnedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: TopicStats2 = TopicStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：分段回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；滑窗打分与段界约束归 [TopicSegmentKernel2]。
 */
class TopicStats2Recorder {

    private var rounds = 0
    private var segments = 0
    private var bounds = 0
    private var accepted = 0
    private var whole = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: TopicMark2) {
        when (mark) {
            TopicMark2.ASSUMED -> assumed++
            TopicMark2.CLAMPED -> clamped++
            TopicMark2.INVALID -> invalid++
            TopicMark2.PLAIN -> Unit
        }
    }

    /** 上报一次主题分段回执。 */
    fun recordSegment(report: TopicReport2) {
        rounds++
        segments += report.segments.size
        bounds += report.bounds.size
        accepted += report.bounds.count { it.accepted }
        if (report.wholeReturned) whole++
        bump(report.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TopicStats2 =
        TopicStats2(
            rounds = rounds,
            segmentCount = segments,
            boundCount = bounds,
            acceptedBoundCount = accepted,
            wholeReturnedCount = whole,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
