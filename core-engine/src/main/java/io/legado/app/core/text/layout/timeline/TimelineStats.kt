package io.legado.app.core.text.layout.timeline

/**
 * 年表版式统计快照：年数、条目总数与各标记次数、页数；只读，不回写裁决。
 *
 * 为什么只读：计数服务于版式复盘（哪些年被压、哪些页半空、挪页是否过量），
 * 不参与落版；空输入给全零，不抛空指针。
 *
 * @property yearCount 归格后的格数（含空档格与省略格）。
 * @property entryCount 入版条目总数（折叠部分也计入）。
 * @property invalidCount 纪年越界次数。
 * @property clampedCount 行上限回落默认值次数。
 * @property foldedCount 条目超上限被折叠次数。
 * @property filledCount 缺年补空档格次数。
 * @property gapElidedCount 跨度过大只插省略格次数。
 * @property movedCount 整行下推新页次数。
 * @property oversizeCount 超整页高独占一页次数。
 * @property pageCount 总页数。
 */
data class TimelineStats(
    val yearCount: Int,
    val entryCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val foldedCount: Int,
    val filledCount: Int,
    val gapElidedCount: Int,
    val movedCount: Int,
    val oversizeCount: Int,
    val pageCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「有一年」。 */
        val Empty: TimelineStats = TimelineStats(
            yearCount = 0,
            entryCount = 0,
            invalidCount = 0,
            clampedCount = 0,
            foldedCount = 0,
            filledCount = 0,
            gapElidedCount = 0,
            movedCount = 0,
            oversizeCount = 0,
            pageCount = 0,
        )

        /**
         * 汇总归格前行、归格结果与分页计划。
         *
         * @param rows 归格前行序列（条目总数、行级标记取自这里）。
         * @param buckets 归格结果（格数、空档 / 省略标记取自这里）。
         * @param plan 分页计划（挪页、超页标记与页数取自这里）。
         */
        fun summarize(
            rows: List<TimelineRow>,
            buckets: List<YearBucket>,
            plan: PageBreakPlan,
        ): TimelineStats = TimelineStats(
            yearCount = buckets.size,
            entryCount = rows.sumOf { it.entries.size },
            invalidCount = rows.count { it.year.invalid },
            clampedCount = rows.count { it.clamped },
            foldedCount = rows.count { it.folded },
            filledCount = buckets.count { it.filled },
            gapElidedCount = buckets.count { it.gapElided },
            movedCount = plan.all.count { it.moved },
            oversizeCount = plan.all.count { it.oversize },
            pageCount = plan.pages.size,
        )
    }
}
