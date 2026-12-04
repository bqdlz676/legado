package io.legado.app.core.text.layout.column

/**
 * 分栏几何统计快照：栏数、各类异常留痕次数、栏宽、余量与切分后矩形总数。
 * 统计只读结果，不回写规格 / 矩形；口径与 [ColumnSpec] / [ColumnBox] / [SpanSplit] 同系。
 *
 * @property columnCount 实际栏数。
 * @property clampedCount 规格被钳制过的次数（单页快照为 0 或 1）。
 * @property invalidCount 非法栏矩形（宽 ≤0）个数。
 * @property collapsedCount 后段耗尽、只留前段的切分次数。
 * @property oversizeCount 跨栏带高于整栏、未切分的次数。
 * @property columnWidthPx 基础栏宽（px）。
 * @property remainderPx 除不尽余量（px）。
 * @property rectangleCount 切分后矩形总数（前段 + 后段之和）。
 */
data class ColumnStats(
    val columnCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val collapsedCount: Int,
    val oversizeCount: Int,
    val columnWidthPx: Int,
    val remainderPx: Int,
    val rectangleCount: Int,
) {

    companion object {

        /**
         * 由规格、栏矩形列表与切分结果拼单页快照。规格缺失时栏数退回矩形个数，
         * 栏宽 / 余量记 0；缺件不抛、不造空框。
         */
        fun from(
            spec: ColumnSpec?,
            boxes: List<ColumnBox>,
            splits: List<SpanSplitResult>,
        ): ColumnStats = ColumnStats(
            columnCount = spec?.count ?: boxes.size,
            clampedCount = if (spec?.clamped == true) 1 else 0,
            invalidCount = boxes.count { it.invalid },
            collapsedCount = splits.count { it.collapsed },
            oversizeCount = splits.count { it.oversize },
            columnWidthPx = spec?.columnWidthPx ?: 0,
            remainderPx = spec?.remainderPx ?: 0,
            rectangleCount = splits.sumOf { it.rectangleCount },
        )

        /**
         * 汇总一批快照：四类次数与矩形总数累加；栏宽 / 余量取首件（同批页口径一致，
         * 供看板回读）。空列表记全零，不除零、不抛。
         */
        fun summarize(pages: List<ColumnStats>): ColumnStats {
            if (pages.isEmpty()) {
                return ColumnStats(0, 0, 0, 0, 0, 0, 0, 0)
            }
            val first = pages.first()
            return ColumnStats(
                columnCount = first.columnCount,
                clampedCount = pages.sumOf { it.clampedCount },
                invalidCount = pages.sumOf { it.invalidCount },
                collapsedCount = pages.sumOf { it.collapsedCount },
                oversizeCount = pages.sumOf { it.oversizeCount },
                columnWidthPx = first.columnWidthPx,
                remainderPx = first.remainderPx,
                rectangleCount = pages.sumOf { it.rectangleCount },
            )
        }
    }
}
