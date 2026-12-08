package io.legado.app.core.host.tablespan

/**
 * 合并单元格展开状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 跨行跨列单元按行列区间逐格展开进占位网格 ② 同一单元被不同标签声明记一条冲突并留双方标签
 * ③ 同标签重复声明不视为冲突 ④ 网格尺寸非正 / 起点为负 / 跨度非正 / 越界判 Failed
 * ⑤ 有冲突落 Degraded，无冲突落 Ready ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class TablespanHost {

    var state: SpanState = SpanState(emptyList(), 0L)
        private set
    var stage: TablespanStage = TablespanStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: TablespanMark = TablespanMark.PLAIN
        private set
    var stats: TablespanStats = TablespanStats.Empty
        private set

    private var grids: List<SpanGrid> = emptyList()

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：区间占位、冲突归属与同标签重复识别只此一处改内部网格，
     * 外部不就地改占位格与冲突标记，保证 Ready/Degraded/Empty/Failed 四态迁移与占位口径一致。
     */
    fun dispatch(event: TablespanEvent): SpanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TablespanEvent.Expand -> onExpand(event.rows, event.cols, event.spans, event.nowMs)
            is TablespanEvent.Reset -> onReset()
        }
    }

    private fun onExpand(rows: Int, cols: Int, spans: List<SpanInput>, nowMs: Long): SpanState {
        if (stage == TablespanStage.Failed) return reject()
        if (rows <= 0 || cols <= 0) {
            fail("网格尺寸非正：rows=$rows, cols=$cols")
            return publish(nowMs)
        }
        if (spans.any { it.row < 0 || it.col < 0 || it.rowSpan <= 0 || it.colSpan <= 0 }) {
            fail("合并起点为负或跨度非正")
            return publish(nowMs)
        }
        if (spans.any { it.row + it.rowSpan > rows || it.col + it.colSpan > cols }) {
            fail("合并区域越界")
            return publish(nowMs)
        }
        if (spans.isEmpty()) {
            stage = TablespanStage.Empty
            lastMark = TablespanMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val occupied = mutableMapOf<String, String>()
        val cells = mutableListOf<PlacedCell>()
        val conflicts = mutableListOf<SpanConflict>()
        for (span in spans) {
            for (r in span.row until span.row + span.rowSpan) {
                for (c in span.col until span.col + span.colSpan) {
                    val key = "$r,$c"
                    if (!occupied.containsKey(key)) {
                        occupied[key] = span.label
                        cells += PlacedCell(r, c, span.label)
                    } else if (occupied[key] != span.label) {
                        conflicts += SpanConflict(r, c, occupied.getValue(key), span.label)
                    }
                }
            }
        }
        val grid = SpanGrid(rows, cols, cells, conflicts)
        grids = grids + grid
        lastMark = if (conflicts.isEmpty()) TablespanMark.PLAIN else TablespanMark.CONFLICT
        stage = if (conflicts.isEmpty()) TablespanStage.Ready else TablespanStage.Degraded
        stats = stats.copy(
            placedCount = stats.placedCount + cells.size,
            conflictCount = stats.conflictCount + conflicts.size,
            successCount = stats.successCount + 1,
        )
        return publish(nowMs)
    }

    private fun onReset(): SpanState {
        grids = emptyList()
        reason = ""
        stage = TablespanStage.Empty
        lastMark = TablespanMark.PLAIN
        return publish(0L)
    }

    private fun reject(): SpanState {
        lastMark = TablespanMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = TablespanStage.Failed
        lastMark = TablespanMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): SpanState {
        state = SpanState(grids, nowMs)
        return state
    }
}
