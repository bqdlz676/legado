package io.legado.app.core.host.tablefold

/**
 * 合并单元格展开宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 按列自上而下扫描；「同上」为显式继承标记，继承上一格确立的值并记 inherited=true。
 * - 空串沿用上格值，溯源坐标随上格，但 inherited=false；顶格空串或「同上」无来源可继承，记未解析。
 * - 存在未解析格记 [TablefoldState.Degraded]；行表为空落 [TablefoldState.Empty]；行宽不齐判非法落 Failed。
 */
sealed interface TablefoldState {

    /** 展开正常，无未解析格。 */
    data class Ready(
        val cells: List<List<FoldedCell>>,
    ) : TablefoldState

    /** 展开完成但有未解析格：[unresolved] 为无来源可继承的格数。 */
    data class Degraded(
        val cells: List<List<FoldedCell>>,
        val unresolved: Int,
    ) : TablefoldState

    /** 行表为空，链路正常。 */
    data object Empty : TablefoldState

    /** 入参非法：携带可读原因，等待下一次展开恢复。 */
    data class Failed(
        val reason: String,
    ) : TablefoldState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [TablefoldState] 一一对应。 */
enum class TablefoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 展开宿主：一次 [expand] 调用迁移一次状态；统计只读累计，不参与继承判定。
 */
class TablefoldHost {

    private var stats: TablefoldStats = TablefoldStats.Empty

    private var state: TablefoldState = TablefoldState.Empty

    /**
     * 展开 [table]，调用时刻 [nowMs] 由外部传入。返回迁移后的状态；非法入参不抛异常，落 Failed。
     * 为什么展开收口在这一个入口：按列自上而下的继承溯源、未解析计数与四态迁移只此一处改内部快照，
     * 外部不就地改写格内文本与溯源坐标，保证 Ready/Degraded/Empty/Failed 口径一致。
     */
    fun expand(table: FoldTable, nowMs: Long): TablefoldState {
        stats = stats.bumpProbe(nowMs)
        val invalid = validate(table)
        if (invalid != null) {
            state = TablefoldState.Failed(invalid)
            stats = stats.bumpMiss()
            return state
        }
        if (table.rows.isEmpty()) {
            state = TablefoldState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val width = table.rows.first().size
        val cells = MutableList(table.rows.size) { MutableList<FoldedCell>(width) { FoldedCell("", 0, 0, false) } }
        var unresolved = 0
        for (col in 0 until width) {
            var lastText: String? = null
            var lastOriginRow = -1
            var lastOriginCol = -1
            for (row in table.rows.indices) {
                val raw = table.rows[row][col].trim()
                val cell = when {
                    raw == MARK_SAME -> inheritAbove(row, col, true, lastText, lastOriginRow, lastOriginCol)
                    raw.isEmpty() -> inheritAbove(row, col, false, lastText, lastOriginRow, lastOriginCol)
                    else -> ownCell(row, col, raw).also {
                        lastText = it.text
                        lastOriginRow = it.originRow
                        lastOriginCol = it.originCol
                    }
                }
                cells[row][col] = cell
                if (cell.text.isEmpty() && cell.originRow == row && cell.originCol == col) {
                    unresolved += 1
                }
            }
        }
        state = if (unresolved > 0) {
            TablefoldState.Degraded(cells.map { it.toList() }, unresolved)
        } else {
            TablefoldState.Ready(cells.map { it.toList() })
        }
        stats = stats.bumpHit(cells.sumOf { it.size })
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): TablefoldState = state

    /** 当前宿主显式状态。 */
    fun stage(): TablefoldStage = when (state) {
        is TablefoldState.Ready -> TablefoldStage.Ready
        is TablefoldState.Degraded -> TablefoldStage.Degraded
        is TablefoldState.Empty -> TablefoldStage.Empty
        is TablefoldState.Failed -> TablefoldStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TablefoldStats = stats

    private fun validate(table: FoldTable): String? {
        if (table.rows.isEmpty()) return null
        val width = table.rows.first().size
        if (width == 0) return "row must not be empty"
        for ((index, row) in table.rows.withIndex()) {
            if (row.size != width) return "row $index width mismatch: ${row.size} != $width"
        }
        return null
    }

    private fun ownCell(row: Int, col: Int, text: String): FoldedCell =
        FoldedCell(text = text, originRow = row, originCol = col, inherited = false)

    private fun inheritAbove(
        row: Int,
        col: Int,
        inherited: Boolean,
        lastText: String?,
        lastOriginRow: Int,
        lastOriginCol: Int,
    ): FoldedCell {
        if (lastText == null) {
            return FoldedCell(text = "", originRow = row, originCol = col, inherited = false)
        }
        return FoldedCell(
            text = lastText,
            originRow = lastOriginRow,
            originCol = lastOriginCol,
            inherited = inherited,
        )
    }

    companion object {
        /** 显式继承标记：仅此标记记 inherited=true。 */
        private const val MARK_SAME = "同上"
    }
}
