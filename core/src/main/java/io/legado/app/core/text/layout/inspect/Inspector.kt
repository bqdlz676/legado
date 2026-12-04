package io.legado.app.core.text.layout.inspect

/**
 * 逐页观感体检：算实测值、与注入容差比对，越限即记一条 [Deviation]。
 *
 * 口径约定：实测值等于容差不算越限（边界可接受）；空页直接跳过，不计入检查页数也不计偏差。
 * 本层只做裁决与留痕，不回改排版、不读全局设置；整章聚合走 [ChapterSummary]，计数走 [InspectStats]。
 */
object Inspector {

    /**
     * 一条越限偏差：指明哪一页、哪条指标、实测多少、容差多少。
     *
     * @property pageOrdinal 偏差所在页序（章内从 0 起）。
     * @property metric 越限指标。
     * @property actual 实测值（px；档数类指标为字号档数）。
     * @property allowed 对应容差（px；档数类指标为允许档数）。
     */
    data class Deviation(
        val pageOrdinal: Int,
        val metric: Metric,
        val actual: Float,
        val allowed: Float,
    )

    /** 一趟体检结果：偏差清单 + 整章结论 + 计数统计。 */
    data class InspectionResult(
        val deviations: List<Deviation>,
        val summary: ChapterSummary,
        val stats: InspectStats,
    )

    /** 批量逐页体检；空页跳过，偏差按页序、指标序稳定排列。 */
    fun inspect(pages: List<PageSnapshot>, tolerances: Tolerances): InspectionResult {
        val deviations = ArrayList<Deviation>()
        val checked = ArrayList<PageSnapshot>()
        var emptyCount = 0

        for (page in pages) {
            if (page.empty) {
                emptyCount += 1
                continue
            }
            checked += page
            val m = PageMetrics.of(page)

            compare(page.ordinal, Metric.CENTER_OFFSET, m.centerOffset, tolerances.centerOffsetMax, deviations)
            compare(page.ordinal, Metric.LINE_HEIGHT_RANGE, m.lineHeightRange, tolerances.lineHeightRangeMax, deviations)
            compare(page.ordinal, Metric.SIDE_MARGIN_GAP, m.sideMarginGap, tolerances.sideMarginGapMax, deviations)
            compare(page.ordinal, Metric.NOTE_FIT_GAP, m.noteFitGap, tolerances.noteFitGapMax, deviations)

            // 字号一条指标带两个口径：档数越限、字号极差越限，各记一条。
            compare(
                page.ordinal,
                Metric.FONT_TIER_SPREAD,
                m.fontTierCount.toFloat(),
                tolerances.maxFontTiers.toFloat(),
                deviations,
            )
            compare(
                page.ordinal,
                Metric.FONT_TIER_SPREAD,
                m.fontSpread,
                tolerances.fontSpreadMax,
                deviations,
            )
        }

        val summary = ChapterSummary.build(deviations)
        val stats = InspectStats.of(
            inspectedPages = checked.size,
            emptyPages = emptyCount,
            deviations = deviations,
        )
        return InspectionResult(deviations, summary, stats)
    }

    /** 实测严格大于容差才记偏差；相等属边界内，不记。 */
    private fun compare(
        ordinal: Int,
        metric: Metric,
        actual: Float,
        allowed: Float,
        out: ArrayList<Deviation>,
    ) {
        if (actual > allowed) {
            out += Deviation(ordinal, metric, actual, allowed)
        }
    }
}
