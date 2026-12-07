package io.legado.app.core.host.layoutcell

/**
 * 栅格落位状态机（纯 JVM，可单测；不读系统钟）。
 * 把行高与逐行字宽起止换算成行列单元格：行号乘行高得 y 坐标，
 * x 起止原样落位；右端点越出版心宽记 Degraded，坐标非法落 Failed。
 */
class LayoutcellHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: CellState = CellState(
        rows = emptyList(),
        rowCount = 0,
        totalHeight = 0,
        maxX = 0,
        lineHeight = 0,
        overflow = false,
        configured = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CellStage = CellStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CellMark = CellMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LayoutcellStats = LayoutcellStats.Empty
        private set

    private var lineHeight: Int? = null
    private var pageWidth: Int? = null
    private val rows: MutableList<CellRow> = mutableListOf()
    private var overflow: Boolean = false
    private var maxX: Int = 0

    /** 事件入口。 */
    fun dispatch(event: CellEvent): CellState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CellEvent.Define -> onDefine(event.lineHeight, event.pageWidth)
            is CellEvent.FeedRow -> onFeedRow(event.xStart, event.xEnd)
            is CellEvent.Close -> onClose()
            CellEvent.Reset -> onReset()
        }
    }

    private fun onDefine(lineHeight: Int, pageWidth: Int): CellState {
        if (lineHeight <= 0 || pageWidth <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CellMark.INVALID
            lastHint = "non-positive-grid"
            stage = CellStage.Failed
            reason = "line height and page width must be positive"
            return state
        }
        this.lineHeight = lineHeight
        this.pageWidth = pageWidth
        reason = null
        lastMark = CellMark.PLAIN
        lastHint = null
        pushState()
        refreshStage()
        return state
    }

    private fun onFeedRow(xStart: Int, xEnd: Int): CellState {
        val lh = lineHeight
        val pw = pageWidth
        if (lh == null || pw == null) {
            lastMark = CellMark.OFF
            lastHint = "no-grid"
            return state
        }
        if (xStart < 0 || xEnd < xStart) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CellMark.INVALID
            lastHint = "invalid-x-range"
            stage = CellStage.Failed
            reason = "x range must be non-negative and ordered"
            return state
        }
        val rowIndex = rows.size
        val yTop = rowIndex * lh
        val yBottom = yTop + lh
        val row = CellRow(
            rowIndex = rowIndex,
            xStart = xStart,
            xEnd = xEnd,
            yTop = yTop,
            yBottom = yBottom,
            lineWidth = xEnd - xStart,
        )
        rows.add(row)
        if (xEnd > pw) {
            overflow = true
            stats = stats.copy(overflowCount = stats.overflowCount + 1)
            lastMark = CellMark.OVERFLOW
            lastHint = "beyond-page-width"
        } else {
            lastMark = CellMark.PLAIN
            lastHint = null
        }
        if (xEnd > maxX) maxX = xEnd
        val blank = if (xStart == xEnd) 1 else 0
        stats = stats.copy(
            rowCount = stats.rowCount + 1,
            blankWidthCount = stats.blankWidthCount + blank,
        )
        pushState()
        refreshStage()
        return state
    }

    private fun onClose(): CellState {
        if (rows.isEmpty()) {
            lastMark = CellMark.EMPTY
            lastHint = "no-row"
            return state
        }
        lastMark = CellMark.PLAIN
        pushState()
        refreshStage()
        return state
    }

    private fun onReset(): CellState {
        lineHeight = null
        pageWidth = null
        rows.clear()
        overflow = false
        maxX = 0
        state = CellState(
            rows = emptyList(),
            rowCount = 0,
            totalHeight = 0,
            maxX = 0,
            lineHeight = 0,
            overflow = false,
            configured = false,
        )
        stage = CellStage.Empty
        reason = null
        lastMark = CellMark.PLAIN
        lastHint = null
        return state
    }

    private fun pushState() {
        val lh = lineHeight ?: 0
        state = CellState(
            rows = rows.toList(),
            rowCount = rows.size,
            totalHeight = rows.size * lh,
            maxX = maxX,
            lineHeight = lh,
            overflow = overflow,
            configured = lineHeight != null,
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == CellStage.Failed) return
        stage = when {
            lineHeight == null -> CellStage.Empty
            overflow -> CellStage.Degraded
            rows.isEmpty() -> CellStage.Empty
            else -> CellStage.Ready
        }
    }
}
