package io.legado.app.core.a2.duration2

/**
 * 时长区间画像只读快照：各算术操作计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：区间在阅读进度链路持续运算，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 运算轮次
 * @param intersectCount 交集运算次数
 * @param unionCount 并集归并次数
 * @param diffCount 差集运算次数
 * @param gapCount 跨夜钟点差次数
 * @param roundCount 档位取整次数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class DurationStats2(
    val rounds: Int,
    val intersectCount: Int,
    val unionCount: Int,
    val diffCount: Int,
    val gapCount: Int,
    val roundCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: DurationStats2 = DurationStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；交并差与取整归 [IntervalCalc]。
 */
class DurationStats2Recorder {

    private var rounds = 0
    private var intersect = 0
    private var union = 0
    private var diff = 0
    private var gap = 0
    private var round = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Mark2) {
        when (mark) {
            Mark2.ASSUMED -> assumed++
            Mark2.CLAMPED -> clamped++
            Mark2.INVALID -> invalid++
            Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次交集结果。 */
    fun recordIntersect(span: HalfOpenSpan) {
        rounds++; intersect++; bump(span.mark)
    }

    /** 上报一次并集结果；相离未合并不计入并集条数。 */
    fun recordUnion(span: HalfOpenSpan?) {
        if (span == null) return
        rounds++; union++; bump(span.mark)
    }

    /** 上报一次差集结果；按剩余段数入账。 */
    fun recordDifference(spans: List<HalfOpenSpan>) {
        rounds++; diff += spans.size
        spans.forEach { bump(it.mark) }
    }

    /** 上报一次跨夜钟点差。 */
    fun recordGap(result: WallClockGap) {
        rounds++; gap++; bump(result.mark)
    }

    /** 上报一次档位取整。 */
    fun recordRound(result: RoundResult) {
        rounds++; round++; bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DurationStats2 =
        DurationStats2(
            rounds = rounds,
            intersectCount = intersect,
            unionCount = union,
            diffCount = diff,
            gapCount = gap,
            roundCount = round,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
