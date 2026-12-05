package io.legado.app.core.a2.tabled2

/**
 * tabled2 统计画像只读快照：块数、行数、单元格数、补位 / 截断 / 空单元格计数与三态分桶。
 *
 * 为什么补位与截断分列：上层对账要分清「源数据缺列被补空」还是「源数据超列被截断」，
 * 两类信号指向不同的数据源修复动作；空单元格单列以便识别整列空缺。
 *
 * @param rounds          入账轮次（每上报一个表格块记一轮）
 * @param blockCount      累计表格块数
 * @param rowCount        累计行数（含表头，不含对齐行）
 * @param cellCount       累计单元格数（补位后的口径）
 * @param paddedRowCount  累计列不足补位行数
 * @param clampedRowCount  累计列超出截断行数
 * @param emptyCellCount  累计空单元格数
 * @param assumedCount    推定态块数
 * @param clampedCount    钳制态块数
 * @param invalidCount    非法态块数
 */
data class Table2Stats2(
    val rounds: Int,
    val blockCount: Int,
    val rowCount: Int,
    val cellCount: Int,
    val paddedRowCount: Int,
    val clampedRowCount: Int,
    val emptyCellCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Table2Stats2 = Table2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：表格块回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；行切分 / 补位截断 / 对齐解析归 [TableKernel2]。
 */
class Table2Stats2Recorder {

    private var rounds = 0
    private var blocks = 0
    private var rows = 0
    private var cells = 0
    private var padded = 0
    private var clamped = 0
    private var emptyCells = 0
    private var assumed = 0
    private var clampedMark = 0
    private var invalid = 0

    private fun bump(mark: Table2Mark2) {
        when (mark) {
            Table2Mark2.ASSUMED -> assumed++
            Table2Mark2.CLAMPED -> clampedMark++
            Table2Mark2.INVALID -> invalid++
            Table2Mark2.PLAIN -> Unit
        }
    }

    /** 上报一个表格块回执。 */
    fun record(block: TableBlock2) {
        rounds++
        blocks++
        rows += 1 + block.rows.size
        cells += block.header.cells.size + block.rows.sumOf { it.cells.size }
        padded += block.paddedRows
        clamped += block.clampedRows
        emptyCells += block.emptyCells
        bump(block.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Table2Stats2 = Table2Stats2(
        rounds = rounds,
        blockCount = blocks,
        rowCount = rows,
        cellCount = cells,
        paddedRowCount = padded,
        clampedRowCount = clamped,
        emptyCellCount = emptyCells,
        assumedCount = assumed,
        clampedCount = clampedMark,
        invalidCount = invalid,
    )
}
