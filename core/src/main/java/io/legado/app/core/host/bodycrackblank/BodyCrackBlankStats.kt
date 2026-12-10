package io.legado.app.core.host.bodycrackblank

/**
 * 兜底情况汇总统计。
 *
 * 用途：统计一批注记中正常件与六类兜底件各占多少，用于评估输入数据质量。
 * 纯函数聚合，无内部可变状态，重复调用结果一致。
 */
data class BodyCrackBlankStats(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val fallbackRatio: Double,
    val infoCount: Int,
    val warningCount: Int,
    val blockCount: Int,
    val emptyBlankCount: Int,
    val zeroMouthCount: Int,
    val negHeightCount: Int,
    val allNanCount: Int,
    val overMaxCount: Int,
    val underMinCount: Int
) {
    companion object {
        /** 空批兜底：全零对象，禁止返回 null。 */
        val EMPTY = BodyCrackBlankStats(
            total = 0,
            normalCount = 0,
            fallbackCount = 0,
            fallbackRatio = 0.0,
            infoCount = 0,
            warningCount = 0,
            blockCount = 0,
            emptyBlankCount = 0,
            zeroMouthCount = 0,
            negHeightCount = 0,
            allNanCount = 0,
            overMaxCount = 0,
            underMinCount = 0
        )
    }
}

/** 兜底结果聚合器。 */
class BodyCrackBlankStatsAggregator {

    /**
     * 汇总一批兜底结果。
     *
     * 口径：兜底总数等于六类分支计数之和；正常件单列，不进任何兜底分支。
     */
    fun summarize(items: List<BodyCrackBlankModel>): BodyCrackBlankStats {
        if (items.isEmpty()) return BodyCrackBlankStats.EMPTY

        var normal = 0
        var empty = 0
        var zeroMouth = 0
        var negHeight = 0
        var allNan = 0
        var overMax = 0
        var underMin = 0

        for (item in items) {
            when (item.reasonCode) {
                BlankReason.NORMAL -> normal++
                BlankReason.EMPTY_BLANK -> empty++
                BlankReason.ZERO_MOUTH -> zeroMouth++
                BlankReason.NEG_HEIGHT -> negHeight++
                BlankReason.ALL_NAN -> allNan++
                BlankReason.OVER_MAX -> overMax++
                BlankReason.UNDER_MIN -> underMin++
            }
        }

        val fallback = empty + zeroMouth + negHeight + allNan + overMax + underMin
        val info = items.count { BlankSeverityMap.of(it.reasonCode) == BlankSeverity.INFO }
        val warning = items.count { BlankSeverityMap.of(it.reasonCode) == BlankSeverity.WARNING }
        val block = items.count { BlankSeverityMap.of(it.reasonCode) == BlankSeverity.BLOCK }
        val ratio = if (items.isEmpty()) 0.0 else fallback.toDouble() / items.size * 100.0

        return BodyCrackBlankStats(
            total = items.size,
            normalCount = normal,
            fallbackCount = fallback,
            fallbackRatio = ratio,
            infoCount = info,
            warningCount = warning,
            blockCount = block,
            emptyBlankCount = empty,
            zeroMouthCount = zeroMouth,
            negHeightCount = negHeight,
            allNanCount = allNan,
            overMaxCount = overMax,
            underMinCount = underMin
        )
    }

    /** 统计指定原因码出现次数，供质检按分支回溯。 */
    fun countByReason(items: List<BodyCrackBlankModel>, reason: Int): Int {
        return items.count { it.reasonCode == reason }
    }

    /** 可使用条目数：阻断级不计入，与 Host.filterUsable 口径一致。 */
    fun usableCount(items: List<BodyCrackBlankModel>): Int {
        return items.count { !BlankSeverityMap.isBlocking(it.reasonCode) }
    }

    /** 可使用条目占全批百分比；空批返回 0，避免除零。 */
    fun usableRatio(items: List<BodyCrackBlankModel>): Double {
        if (items.isEmpty()) return 0.0
        return usableCount(items).toDouble() / items.size * 100.0
    }
}
