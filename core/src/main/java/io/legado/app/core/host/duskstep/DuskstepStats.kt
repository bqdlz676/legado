package io.legado.app.core.host.duskstep

/**
 * 五段时长统计：归并出昼、晨昏、夜三类汇总分钟数，并对账五段之和是否等于一日。
 * 统计只读计划结果，不回改边界。
 */

/** 分段统计结果；比率为 0..1 的小数，无有效计划时字段落 0。 */
data class StepStats(
    val segmentCount: Int,
    val dayMinutes: Int,
    val twilightMinutes: Int,
    val nightMinutes: Int,
    val dayRatio: Double,
    val twilightRatio: Double,
    val nightRatio: Double,
    val longestLabel: SegmentLabel,
    val sumMinutes: Int,
    val consistent: Boolean,
) {
    companion object {
        /** 空计划兜底：全部归零，比率 0，对账为 false。 */
        fun empty(): StepStats = StepStats(
            segmentCount = 0,
            dayMinutes = 0,
            twilightMinutes = 0,
            nightMinutes = 0,
            dayRatio = 0.0,
            twilightRatio = 0.0,
            nightRatio = 0.0,
            longestLabel = SegmentLabel.NIGHT_MORNING,
            sumMinutes = 0,
            consistent = false,
        )
    }
}

/** 统计计算器：按标签归并时长，不依赖具体边界数值。 */
class DuskstepStats {

    /**
     * 汇总五段时长。
     * 口径：昼只计 DAY；晨昏计两段 TWILIGHT；夜计两段 NIGHT_MORNING 与 NIGHT_EVENING。
     * 三类之和应等于五段之和，再与 1440 对账，防止边界缺口被静默吞掉。
     */
    fun summarize(plan: StepPlanResult): StepStats {
        if (!plan.isOk) return StepStats.empty()

        var day = 0
        var twilight = 0
        var night = 0
        var total = 0
        var longest = SegmentLabel.NIGHT_MORNING
        var longestDuration = -1

        for (segment in plan.segments) {
            total += segment.duration
            // 同时记录最长段：并列时先遇到的段保留，顺序由 plan 给定，结果确定。
            if (segment.duration > longestDuration) {
                longestDuration = segment.duration
                longest = segment.label
            }
            when (segment.label) {
                SegmentLabel.DAY -> day += segment.duration
                SegmentLabel.TWILIGHT_MORNING, SegmentLabel.TWILIGHT_EVENING -> twilight += segment.duration
                SegmentLabel.NIGHT_MORNING, SegmentLabel.NIGHT_EVENING -> night += segment.duration
            }
        }

        // 三类归并必须等于五段总和；不等说明标签有遗漏，对账置 false。
        val reconciled = day + twilight + night == total
        val dayRatio = ratio(day, total)
        val twilightRatio = ratio(twilight, total)
        val nightRatio = ratio(night, total)
        return StepStats(
            segmentCount = plan.segments.size,
            dayMinutes = day,
            twilightMinutes = twilight,
            nightMinutes = night,
            dayRatio = dayRatio,
            twilightRatio = twilightRatio,
            nightRatio = nightRatio,
            longestLabel = longest,
            sumMinutes = total,
            consistent = reconciled && total == StepBoundaries.DAY_MINUTES,
        )
    }

    /** 夜与昼的时长差：正值夜长、负值昼长；排布亮度权重时按差值倾向决定夜间权重。 */
    fun nightMinusDay(stats: StepStats): Int = stats.nightMinutes - stats.dayMinutes

    /** 夜是否长于昼：时长差为正即夜长，相等不算夜长。 */
    fun isNightLonger(stats: StepStats): Boolean = stats.nightMinutes > stats.dayMinutes

    /** 晨昏合计占比：展示暮色窗口用；占比直接取归并后的 twilightRatio，不在此处另算一遍。 */
    fun twilightShare(stats: StepStats): Double = stats.twilightRatio

    /** 昼是否长于夜：时长差为正即昼长，相等不算昼长。 */
    fun isDayLonger(stats: StepStats): Boolean = stats.dayMinutes > stats.nightMinutes

    /** 昼与夜之外的暮色窗口分钟数：晨昏两段合计；单列口径避免暮色窗口被误并进昼或夜。 */
    fun twilightTotal(stats: StepStats): Int = stats.twilightMinutes

    /** 五段是否齐全：计划正常且段数为 5，缺段则下游统计不可信。 */
    fun isComplete(stats: StepStats): Boolean = stats.segmentCount == 5

    /** 通用占比除数保护：总数为 0 时回 0。 */
    private fun ratio(part: Int, total: Int): Double =
        if (total == 0) 0.0 else part.toDouble() / total.toDouble()
}
