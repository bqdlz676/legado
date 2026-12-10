package io.legado.app.core.a2.tablex2

/**
 * 表格批次只读统计快照。
 *
 * @param tableCount 有效表格数（invalid 不计入）
 * @param raggedCount 行列不齐表格数
 * @param emptyRowCount 含被剔除全空行的表格数
 * @param truncatedCount 存在单元格被截断的表格数
 * @param invalidCount 非法入参表格数
 * @param avgColWidth 平均列宽（各列宽之和 / 列数）；无列为 0
 */
data class TableStats(
    val tableCount: Long,
    val raggedCount: Long,
    val emptyRowCount: Long,
    val truncatedCount: Long,
    val invalidCount: Long,
    val avgColWidth: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: TableStats = TableStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 表格统计累加器：规整矩阵与对齐结果就地上报，取 [snapshot] 冻结一帧。
 *
 * 为什么列宽均值按列摊：表与表列数不同，按表摊会让宽表拉高均值；按列摊才
 * 反映「一列平均多宽」，供排版侧估算版面宽度。
 */
class TableStatsRecorder {

    private var tableCount = 0L
    private var raggedCount = 0L
    private var emptyRowCount = 0L
    private var truncatedCount = 0L
    private var invalidCount = 0L
    private var totalWidth = 0L
    private var totalColumns = 0L

    /** 上报一张规整矩阵。invalid 矩阵不计入表格数与各类标记。 */
    fun record(grid: GridTable) {
        if (grid.invalid) {
            invalidCount++
            return
        }
        tableCount++
        if (grid.ragged) raggedCount++
        if (grid.emptyRow) emptyRowCount++
    }

    /** 上报一张对齐结果；截断标记单独入账，列宽并入均值口径。 */
    fun record(aligned: AlignedTable) {
        if (aligned.truncated) truncatedCount++
        totalWidth += aligned.colWidths.sum()
        totalColumns += aligned.colWidths.size
    }

    /** 取当前计数只读快照；均值无列返 0 不除零。 */
    fun snapshot(): TableStats {
        val avg = if (totalColumns == 0L) 0.0 else totalWidth.toDouble() / totalColumns
        return TableStats(
            tableCount = tableCount,
            raggedCount = raggedCount,
            emptyRowCount = emptyRowCount,
            truncatedCount = truncatedCount,
            invalidCount = invalidCount,
            avgColWidth = avg,
        )
    }
}
