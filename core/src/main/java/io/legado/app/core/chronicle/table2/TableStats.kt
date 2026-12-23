package io.legado.app.core.chronicle.table2

/**
 * 表格批次只读统计快照。
 *
 * @param rowCount 行数
 * @param overflowCount 含超宽单元格的行数
 * @param nullCount 空值单元格数（null 与空白串计为一空值）
 * @param avgRowLen 平均行长（各单元格字符数之和 / 行数）；无行为 0，不除零
 */
data class TableRowStats(
    val rowCount: Long,
    val overflowCount: Long,
    val nullCount: Long,
    val avgRowLen: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: TableRowStats = TableRowStats(0, 0, 0, 0.0)
    }
}

/**
 * 表格统计累加器：对齐行就地上报，[snapshot] 冻结一帧只读快照。
 *
 * 行长均值按行摊：行长反映「一行占多少版面」，按单元格摊会被列数多的表扭曲。
 */
class TableRowStatsRecorder {

    private var rowCount = 0L
    private var overflowCount = 0L
    private var nullCount = 0L
    private var totalLen = 0L

    /** 上报一行；空值单元格单独入账，字符数并入行长口径。 */
    fun record(row: Row) {
        rowCount++
        if (row.overflow) overflowCount++
        for (cell in row.cells) {
            if (cell.isBlank()) {
                nullCount++
            } else {
                totalLen += cell.length
            }
        }
    }

    /** 取当前计数只读快照；无行时行长均值返 0。 */
    fun snapshot(): TableRowStats {
        val avg = if (rowCount == 0L) 0.0 else totalLen.toDouble() / rowCount
        return TableRowStats(
            rowCount = rowCount,
            overflowCount = overflowCount,
            nullCount = nullCount,
            avgRowLen = avg,
        )
    }
}
