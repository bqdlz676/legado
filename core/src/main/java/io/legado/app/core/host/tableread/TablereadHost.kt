package io.legado.app.core.host.tableread

/**
 * 表格切分宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 分隔符三种：制表符 `\t`、半角竖线 `|`、全角竖线「丨」；一行内逐一切列。
 * - 规整列数取出现频次最高的列宽，频次并列时取较宽者；表头取首个列宽达标的行。
 * - 各行列宽不齐记 [TablereadState.Degraded]，附带最短行号 1 起编号与最短列宽。
 * - 文本全空落 [TablereadState.Empty]；不含任何分隔符判非法，落 [TablereadState.Failed]。
 */
sealed interface TablereadState {

    /** 正常出表，列宽齐整。 */
    data class Ready(
        val rows: List<RawRow>,
        val colCount: Int,
        val headerLine: Int,
    ) : TablereadState

    /** 出表正常但行宽不齐：[shortestLine] 为最短行 1 起行号，[minWidth] 为最短列宽。 */
    data class Degraded(
        val rows: List<RawRow>,
        val colCount: Int,
        val headerLine: Int,
        val shortestLine: Int,
        val minWidth: Int,
    ) : TablereadState

    /** 文本为空或剔除空行后无内容，链路正常。 */
    data object Empty : TablereadState

    /** 入参非法：携带可读原因，等待下一次切表恢复。 */
    data class Failed(
        val reason: String,
    ) : TablereadState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [TablereadState] 一一对应。 */
enum class TablereadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 切表宿主：一次 [parse] 调用迁移一次状态；统计只读累计，不参与列宽判定。
 */
class TablereadHost {

    private var stats: TablereadStats = TablereadStats.Empty

    private var state: TablereadState = TablereadState.Empty

    /**
     * 切分 [text]，调用时刻 [nowMs] 由外部传入。返回迁移后的状态；非法入参不抛异常，落 Failed。
     * 为什么切表收口在这一个入口：分隔符切列、规整列宽与表头选取只此一处改内部行表，
     * 外部不就地改写单元格与行号，保证 Ready/Degraded/Empty/Failed 四态口径一致。
     */
    fun parse(text: String, nowMs: Long): TablereadState {
        stats = stats.bumpProbe(nowMs)
        val lines = text.split('\n').map { it.trimEnd('\r') }
        val kept = lines.withIndex().filter { it.value.isNotBlank() }
        if (kept.isEmpty()) {
            state = TablereadState.Empty
            stats = stats.bumpMiss()
            return state
        }
        if (!kept.any { LINE_DELIMITER.containsMatchIn(it.value) }) {
            state = TablereadState.Failed("no table delimiter in text")
            stats = stats.bumpMiss()
            return state
        }
        val rows = kept.map { indexed ->
            val cells = indexed.value.split(LINE_DELIMITER).map { it.trim() }
            RawRow(line = indexed.index + 1, cells = cells)
        }
        val colCount = regularColCount(rows)
        val headerLine = headerLine(rows, colCount)
        val widths = rows.map { it.cells.size }
        state = if (widths.all { it == colCount }) {
            TablereadState.Ready(rows, colCount, headerLine)
        } else {
            val minWidth = widths.min()
            val shortestLine = rows.first { it.cells.size == minWidth }.line
            TablereadState.Degraded(rows, colCount, headerLine, shortestLine, minWidth)
        }
        stats = stats.bumpHit(rows.size)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): TablereadState = state

    /** 当前宿主显式状态。 */
    fun stage(): TablereadStage = when (state) {
        is TablereadState.Ready -> TablereadStage.Ready
        is TablereadState.Degraded -> TablereadStage.Degraded
        is TablereadState.Empty -> TablereadStage.Empty
        is TablereadState.Failed -> TablereadStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TablereadStats = stats

    private fun regularColCount(rows: List<RawRow>): Int {
        val freq = LinkedHashMap<Int, Int>()
        for (row in rows) {
            val w = row.cells.size
            freq[w] = (freq[w] ?: 0) + 1
        }
        var bestWidth = 0
        var bestCount = -1
        for ((width, count) in freq) {
            if (count > bestCount || (count == bestCount && width > bestWidth)) {
                bestWidth = width
                bestCount = count
            }
        }
        return bestWidth
    }

    private fun headerLine(rows: List<RawRow>, colCount: Int): Int {
        val first = rows.firstOrNull { it.cells.size == colCount }
        return (first ?: rows.first()).line
    }

    companion object {
        /** 三种合法分隔符：制表符、半角竖线、全角竖线「丨」。 */
        private val LINE_DELIMITER = Regex("[|\\t丨]")
    }
}
