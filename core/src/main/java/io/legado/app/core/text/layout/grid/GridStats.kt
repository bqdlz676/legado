package io.legado.app.core.text.layout.grid

/**
 * 单页网格统计快照：版心占比、四边留白、实际栏数、钳制与降级标记。
 * 统计只读结果快照，不回写网格或留白；口径与 [PageInsets] / [ColumnGrid] 同系。
 */
data class GridStats(
    val pageWidth: Float,
    val pageHeight: Float,
    val areaWidth: Float,
    val areaHeight: Float,
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
    val actualColumnCount: Int,
    val insetClamped: Boolean,
    val gridDowngraded: Boolean,
) {

    /** 版心占页面面积比；页面面积 ≤ 0 记 0，不拿负面积稀释。 */
    val areaRatio: Float
        get() {
            val pageArea = pageWidth * pageHeight
            if (pageArea <= 0f) return 0f
            return (areaWidth * areaHeight) / pageArea
        }

    companion object {

        /**
         * 由页面尺寸、留白、版心与网格拼单页快照。
         * 版心或网格缺失时对应宽高 / 栏数记 0，降级标记记 `false`，不抛空指针。
         */
        fun from(
            pageWidth: Float,
            pageHeight: Float,
            insets: PageInsets,
            area: TextArea?,
            grid: ColumnGrid?,
        ): GridStats = GridStats(
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            areaWidth = area?.width ?: 0f,
            areaHeight = area?.height ?: 0f,
            top = insets.top,
            bottom = insets.bottom,
            left = insets.left,
            right = insets.right,
            actualColumnCount = grid?.actualColumnCount ?: 0,
            insetClamped = insets.clamped,
            gridDowngraded = grid?.downgraded ?: false,
        )

        /** 汇总一组单页快照：平均版心占比、钳制页数、降级页数、各页栏数回读。 */
        fun summarize(pages: List<GridStats>): GridBatchSummary {
            val count = pages.size
            var ratioSum = 0f
            var clamped = 0
            var downgraded = 0
            val columnCountByPage = ArrayList<Int>(count)
            for (page in pages) {
                ratioSum += page.areaRatio
                if (page.insetClamped) clamped += 1
                if (page.gridDowngraded) downgraded += 1
                columnCountByPage += page.actualColumnCount
            }
            val averageRatio = if (count == 0) 0f else ratioSum / count
            return GridBatchSummary(
                pageCount = count,
                averageAreaRatio = averageRatio,
                clampedPageCount = clamped,
                downgradedPageCount = downgraded,
                columnCountByPage = columnCountByPage,
            )
        }
    }
}

/**
 * 一批页面的网格汇总（不可变纯数据；供上层看板与降级留痕消费）。
 *
 * @property pageCount 汇总页数；空列表记 0。
 * @property averageAreaRatio 各页版心占比的算术平均。
 * @property clampedPageCount 留白被钳制过的页数（钳制次数按页计）。
 * @property downgradedPageCount 网格被降级过的页数（降级次数按页计）。
 * @property columnCountByPage 各页实际栏数，顺序与输入一致。
 */
data class GridBatchSummary(
    val pageCount: Int,
    val averageAreaRatio: Float,
    val clampedPageCount: Int,
    val downgradedPageCount: Int,
    val columnCountByPage: List<Int>,
)
