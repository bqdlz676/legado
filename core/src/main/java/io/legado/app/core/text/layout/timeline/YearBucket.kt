package io.legado.app.core.text.layout.timeline

/**
 * 年表归格结果：同年条目并为一格，附空档 / 省略格标记。
 *
 * @property year 该格纪年锚。
 * @property rows 并入本格的行；空档格与省略格为空表。
 * @property filled 缺年补出的空档格（fillGaps=true 且相邻有纪年之间有缺年）。
 * @property gapElided 跨度过大、只插一条省略格代替整段缺年。
 */
data class YearBucket(
    val year: EraYear,
    val rows: List<TimelineRow>,
    val filled: Boolean,
    val gapElided: Boolean,
) {

    /** 本格条目汇总（折叠原文也计入统计；可见性归行层裁决）。 */
    val entries: List<String> get() = rows.flatMap { it.entries }

    companion object {
        const val DEFAULT_GAP_FILL_LIMIT = 20

        /**
         * 归格：同年并入一格，按公元年升序稳定排列；可选为缺年补空档。
         *
         * 〔稳定口径〕同一公元年的多行保留入序；升序排序为稳定排序，同键不换位。
         * 〔空档口径〕fillGaps=true 时，相邻有纪年之间的缺年逐年插 [filled] 格；
         * 缺年数超过 [gapFillLimit] 不再逐年铺开，只插一条 [gapElided] 省略格，
         * 位置贴前一年之后，避免长段空白把时间轴拉散。
         *
         * @param rows 入序行；不改入参。
         * @param fillGaps true 时为缺年补空档；false 只归格排序。
         * @param gapFillLimit 可逐一年补入的缺年跨度上限（年数）；超出只插省略格。
         */
        fun bucket(
            rows: List<TimelineRow>,
            fillGaps: Boolean,
            gapFillLimit: Int = DEFAULT_GAP_FILL_LIMIT,
        ): List<YearBucket> {
            val byYear = linkedMapOf<Int, MutableList<TimelineRow>>()
            for (row in rows) {
                val group = byYear.getOrPut(row.year.sortKey) { mutableListOf() }
                group += row
            }
            // 稳定升序：sortedBy 保留同键入序；同键已在上方并入一组。
            val present = byYear.entries.sortedBy { it.key }.map { (_, group) ->
                YearBucket(year = group.first().year, rows = group, filled = false, gapElided = false)
            }
            if (!fillGaps || present.size <= 1) return present

            val out = mutableListOf<YearBucket>()
            var prev: YearBucket? = null
            for (cur in present) {
                if (prev != null) {
                    val missing = cur.year.year - prev.year.year - 1
                    if (missing > 0) {
                        if (missing <= gapFillLimit) {
                            for (y in prev.year.year + 1 until cur.year.year) {
                                out += YearBucket(
                                    year = EraYear.placeholder(y, "缺年"),
                                    rows = emptyList(),
                                    filled = true,
                                    gapElided = false,
                                )
                            }
                        } else {
                            // 跨度过大：只插一条省略格；原段不逐年铺，长空白由上层折叠呈现。
                            out += YearBucket(
                                year = EraYear.placeholder(prev.year.year + 1, "……"),
                                rows = emptyList(),
                                filled = false,
                                gapElided = true,
                            )
                        }
                    }
                }
                out += cur
                prev = cur
            }
            return out
        }
    }
}
