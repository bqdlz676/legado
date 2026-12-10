package io.legado.app.core.a2.timeline2

/**
 * 时间轴只读统计快照：归并与吸附结束后任何操作都不改这份数值。
 *
 * @param slotCount 归并条目总数（含被压下的交叠条目）
 * @param overlapCount 交叠条目条数
 * @param zeroLenCount 零长度条目条数
 * @param keptCount 吸附阶段偏移过大、保留原值的条数
 * @param invalidCount 网格非法被判 Invalid 的条数
 * @param totalSpan 时间轴总跨度 = 最大结束时刻 − 最小起始时刻；空集为 0
 */
data class TimelineStats(
    val slotCount: Int,
    val overlapCount: Int,
    val zeroLenCount: Int,
    val keptCount: Int,
    val invalidCount: Int,
    val totalSpan: Double,
) {

    companion object {

        /** 空时间轴归零快照：所有计数为 0，跨度为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: TimelineStats = TimelineStats(
            slotCount = 0,
            overlapCount = 0,
            zeroLenCount = 0,
            keptCount = 0,
            invalidCount = 0,
            totalSpan = 0.0,
        )

        /**
         * 由累加器装快照；空集跨度交归零口径，堵住空序列取极值的异常。
         */
        fun snapshot(
            slotCount: Int,
            overlapCount: Int,
            zeroLenCount: Int,
            keptCount: Int,
            invalidCount: Int,
            totalSpan: Double,
        ): TimelineStats = TimelineStats(
            slotCount = slotCount,
            overlapCount = overlapCount,
            zeroLenCount = zeroLenCount,
            keptCount = keptCount,
            invalidCount = invalidCount,
            totalSpan = totalSpan,
        )
    }
}

/**
 * 时间轴统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么跨度在累加器里维护极值而不是快照时重算：条目分批进入，快照时刻手里只有
 * 计数；保留最小起点与最大终点两个极值，跨度可在任意批次边界一次性算出，不必回存
 * 全部条目。
 */
class TimelineStatsRecorder {

    private var slots = 0
    private var overlap = 0
    private var zeroLen = 0
    private var kept = 0
    private var invalid = 0
    private var minStart: Double? = null
    private var maxEnd: Double? = null

    /** 记一批归并计划；条目极值并入跨度口径。 */
    fun addPlan(plan: SlotPlan) {
        slots += plan.slots.size
        overlap += plan.overlapCount
        zeroLen += plan.zeroLenCount
        for (slot in plan.slots) {
            minStart = minStart?.coerceAtMost(slot.start) ?: slot.start
            maxEnd = maxEnd?.coerceAtLeast(slot.end) ?: slot.end
        }
    }

    /** 记一条吸附结论；保留原值与非法分别留痕。 */
    fun addSnap(outcome: SnapOutcome) {
        when (outcome) {
            is SnapOutcome.Kept -> kept += 1
            is SnapOutcome.Invalid -> invalid += 1
            is SnapOutcome.Aligned -> Unit
        }
    }

    /** 直接记一条非法条目；不并入条目与跨度计数。 */
    fun addInvalid() {
        invalid += 1
    }

    /** 复制当前计数为只读快照；空集跨度为 0。 */
    fun snapshot(): TimelineStats {
        val span = if (minStart != null && maxEnd != null) {
            (maxEnd!! - minStart!!).coerceAtLeast(0.0)
        } else {
            0.0
        }
        return TimelineStats.snapshot(
            slotCount = slots,
            overlapCount = overlap,
            zeroLenCount = zeroLen,
            keptCount = kept,
            invalidCount = invalid,
            totalSpan = span,
        )
    }
}
