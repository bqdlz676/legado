package io.legado.app.core.host.noonstep

/**
 * 分段统计结果；各段时长为依据边界推算的已知跨度，未覆盖区间不计入。
 */
data class SolarStepDuration(
    val nightBeforeDawn: Int,
    val dawnTwilight: Int,
    val day: Int,
    val duskTwilight: Int,
    val nightAfterDusk: Int,
    val knownSpan: Int
)

/**
 * 时间带汇总：最长带、已覆盖分钟数、夜段合计与带数。
 * 空方案最长带记 null，其余数值为 0。
 */
data class SolarBandSummary(
    val longest: SolarBand?,
    val coverageMinutes: Int,
    val nightTotal: Int,
    val bandCount: Int
)

/**
 * 分段统计 Host：由边界推时长、按标签计数、汇总时间带，纯函数无外部状态。
 */
class SolarStepStats {

    private val dayMinutes = 1440

    /**
     * 由边界推算各段时长；边界为 -1 或逆序时对应段时长记 0，避免出现负数跨度。
     */
    fun durations(plan: SolarStepPlan): SolarStepDuration {
        val b = plan.boundary
        val dawn = spanOrZero(b.dawnTwilightStart, b.dayStart)
        val day = spanOrZero(b.dayStart, b.dayEnd)
        val dusk = spanOrZero(b.dayEnd, b.duskTwilightEnd)
        val nightBefore = if (b.dawnTwilightStart < 0) 0 else b.dawnTwilightStart
        val nightAfter = if (b.duskTwilightEnd < 0) 0 else dayMinutes - b.duskTwilightEnd
        val known = dawn + day + dusk
        return SolarStepDuration(nightBefore, dawn, day, dusk, nightAfter, known)
    }

    /**
     * 统计各标签样本条数；空方案各项为 0，返回 Map 确定性可复现。
     */
    fun counts(plan: SolarStepPlan): Map<SolarSegment, Int> {
        val result = enumValues<SolarSegment>().associateWith { 0 }.toMutableMap()
        for (p in plan.points) {
            result[p.segment] = result.getValue(p.segment) + 1
        }
        return result
    }

    /**
     * 汇总五带：最长带按时长取最大，等值按枚举序靠前；夜段合计晨前与暮后两条。
     * coverageMinutes 为非夜三带之和，便于评估昼蒙覆盖比例。
     */
    fun summarizeBands(plan: SolarStepPlan): SolarBandSummary {
        val bands = bandsOf(plan.boundary)
        if (bands.isEmpty()) {
            return SolarBandSummary(null, 0, 0, 0)
        }
        val longest = bands.sortedWith(
            compareByDescending<SolarBand> { it.durationMinutes }.thenBy { it.segment.ordinal }
        ).first()
        val coverage = bands.filter { it.segment != SolarSegment.NIGHT }.sumOf { it.durationMinutes }
        val nightTotal = bands.filter { it.segment == SolarSegment.NIGHT }.sumOf { it.durationMinutes }
        return SolarBandSummary(longest, coverage, nightTotal, bands.size)
    }

    /** 依据边界重建五带，逻辑与 Host 的 bands 保持同一口径。 */
    private fun bandsOf(b: SolarStepBoundary): List<SolarBand> {
        return listOf(
            band(SolarSegment.NIGHT, 0, b.dawnTwilightStart),
            band(SolarSegment.DAWN_TWILIGHT, b.dawnTwilightStart, b.dayStart),
            band(SolarSegment.DAY, b.dayStart, b.dayEnd),
            band(SolarSegment.DUSK_TWILIGHT, b.dayEnd, b.duskTwilightEnd),
            band(SolarSegment.NIGHT, b.duskTwilightEnd, dayMinutes)
        )
    }

    /** 通用时间带构造：端点缺失或逆序时时长记 0。 */
    private fun band(segment: SolarSegment, from: Int, to: Int): SolarBand {
        val duration = if (from < 0 || to < 0 || to < from) 0 else to - from
        return SolarBand(segment, from, to, duration)
    }

    /** 通用跨度换算：边界缺失或逆序时归零。 */
    private fun spanOrZero(from: Int, to: Int): Int {
        if (from < 0 || to < 0 || to < from) return 0
        return to - from
    }
}
