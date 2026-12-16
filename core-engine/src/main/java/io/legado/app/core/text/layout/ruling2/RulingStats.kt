package io.legado.app.core.text.layout.ruling2

/**
 * 界栏规划只读统计快照：列数、界行条数、merged / residual / overTight / rescale
 * 计数、平均栏宽。统计只回读结果，不回写栏位、缝宽与网格。
 *
 * @property columnCount 栏列数。
 * @property lineCount 界行线条数。
 * @property mergedCount 余数并入末列的栏数。
 * @property residualCount 余数单列成末列的栏数。
 * @property overTightCount 缝宽压线回弹的次数（单页快照为 0 或 1）。
 * @property rescaleCount 字号档变化触发线距重算的次数（单页快照为 0 或 1）。
 * @property averageColumnWidthPx 平均栏宽（px，整数取整）；空样本记 0，不除零。
 */
data class RulingStats(
    val columnCount: Int,
    val lineCount: Int,
    val mergedCount: Int,
    val residualCount: Int,
    val overTightCount: Int,
    val rescaleCount: Int,
    val averageColumnWidthPx: Int,
) {

    companion object {

        /** 空快照：一切归零，供空页面与未接线兜底。 */
        val EMPTY = RulingStats(0, 0, 0, 0, 0, 0, 0)

        /**
         * 由栏位、网格与缝宽裁决拼单页快照。栏位为空时直接落 [EMPTY]，
         * 缺缝宽裁决按未压线计；不抛空指针、不造空框。
         */
        fun from(
            columns: List<RulingColumn>,
            grid: RulingGrid,
            gutter: GutterPlan?,
        ): RulingStats {
            if (columns.isEmpty()) return EMPTY
            val totalWidth = columns.sumOf { it.widthPx }
            return RulingStats(
                columnCount = columns.size,
                lineCount = grid.lines.size,
                mergedCount = columns.count { it.merged },
                residualCount = columns.count { it.residual },
                overTightCount = if (gutter?.overTight == true) 1 else 0,
                rescaleCount = if (grid.rescale) 1 else 0,
                averageColumnWidthPx = totalWidth / columns.size,
            )
        }
    }
}
