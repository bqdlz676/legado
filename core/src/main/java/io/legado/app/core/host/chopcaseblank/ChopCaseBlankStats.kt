package io.legado.app.core.host.chopcaseblank

/**
 * 六种兜底批量汇总（Stats 层）。
 *
 * 职责：按案例计数、统计兜底件数、合格件数与边界收口件数。
 * 边界：空列表返回全零确定对象，不抛异常。
 */

/** 兜底汇总结果。counts 以案例为键，未出现的案例记 0。 */
data class ChopCaseBlankSummary(
    val counts: Map<BlankCase, Int>,
    val fallbackCount: Int,
    val normalCount: Int,
    val upperClamped: Int,
    val lowerClamped: Int,
    /** 原始入参含 NaN 的件数。 */
    val nanCount: Int,
    /** 兜底结果到最近区间边界的最小余量；无件为 0。 */
    val minMarginMm: Double,
    val total: Int
)

object ChopCaseBlankStats {

    /**
     * 汇总一批兜底结果。
     * 为什么按案例建表：六种兜底各自对应不同的上游坏数据来源，
     * 分列计数才能看出是缺字段多还是越界多，便于回头补采集口径。
     * 幂等：只读列表，不修改元素。
     */
    fun summarize(results: List<ChopCaseBlankResult>): ChopCaseBlankSummary {
        val counts = HashMap<BlankCase, Int>()
        for (case in BlankCase.values()) {
            counts[case] = 0
        }
        var fallback = 0
        var normal = 0
        var upper = 0
        var lower = 0
        var nan = 0
        var minMargin = Double.MAX_VALUE

        for (r in results) {
            counts[r.caseKey] = (counts[r.caseKey] ?: 0) + 1
            if (r.fallbackUsed) {
                fallback += 1
            } else {
                normal += 1
            }
            if (r.clampedUpper) {
                upper += 1
            }
            if (r.clampedLower) {
                lower += 1
            }
            if (r.rawLengthMm.isNaN() || r.rawHeadMm.isNaN() || r.rawTailMm.isNaN()) {
                nan += 1
            }
            val margin = ChopCaseBlankModel.marginToBound(r)
            if (margin < minMargin) {
                minMargin = margin
            }
        }

        return ChopCaseBlankSummary(
            counts = counts.toMap(),
            fallbackCount = fallback,
            normalCount = normal,
            upperClamped = upper,
            lowerClamped = lower,
            nanCount = nan,
            minMarginMm = if (results.isEmpty()) 0.0 else minMargin,
            total = results.size
        )
    }

    /**
     * 指定案例件数；案例为空或未出现返回 0，不抛异常。
     */
    fun countOf(summary: ChopCaseBlankSummary, case: BlankCase): Int {
        return summary.counts[case] ?: 0
    }

    /**
     * 指定案例占比；空批返回 0，不除零。
     */
    fun shareOf(summary: ChopCaseBlankSummary, case: BlankCase): Double {
        if (summary.total == 0) {
            return 0.0
        }
        return countOf(summary, case).toDouble() / summary.total
    }

    /**
     * 兜底占比：落在 [0,1]；空批返回 0，不除零。
     */
    fun fallbackShare(summary: ChopCaseBlankSummary): Double {
        if (summary.total == 0) {
            return 0.0
        }
        return summary.fallbackCount.toDouble() / summary.total
    }

    /**
     * 边界收口率：被压上限或托下限的件数占比。
     * 适用条件：越界坏数据偏多时，提示上游采集口径需要收紧。
     */
    fun clampShare(summary: ChopCaseBlankSummary): Double {
        if (summary.total == 0) {
            return 0.0
        }
        return (summary.upperClamped + summary.lowerClamped).toDouble() / summary.total
    }
}
