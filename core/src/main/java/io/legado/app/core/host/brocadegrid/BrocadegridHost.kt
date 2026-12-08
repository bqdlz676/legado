package io.legado.app.core.host.brocadegrid

// 版心铺格状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。

class BrocadegridHost {

    /** 当前铺格结论（不可变，外部只读）。 */
    var state: GridResolution = blankState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: GridStage = GridStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GridMark = GridMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrocadegridStats = BrocadegridStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: GridEvent): GridResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GridEvent.Inspect -> onInspect(event)
            GridEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: GridEvent.Inspect): GridResolution {
        if (e.pageWidth < 0 || e.pageHeight < 0 || e.cellW < 0 || e.cellH < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = GridMark.INVALID
            lastHint = "brocadegrid-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = GridStage.Failed
            return state
        }
        if (e.cellW == 0 || e.cellH == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = GridMark.INVALID
            lastHint = "brocadegrid-cell-zero"
            reasonCode = CODE_CELL_ZERO
            stage = GridStage.Failed
            return state
        }
        if (e.pageWidth == 0 || e.pageHeight == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = GridMark.EMPTY_PAGE
            lastHint = "brocadegrid-empty-page"
            reasonCode = 0
            state = GridResolution(
                reason = GridReason.EMPTY_PAGE,
                messageKey = "brocadegrid-empty-page",
                adviceKey = "brocadegrid-advice-set-page",
                resolved = false,
                pageWidth = e.pageWidth,
                pageHeight = e.pageHeight,
                cellW = e.cellW,
                cellH = e.cellH,
                cols = 0,
                rows = 0,
                remW = 0,
                remH = 0,
                needPad = false,
                symmetricPad = false,
                wideRemainder = false,
            )
            stage = GridStage.Empty
            return state
        }
        val cols = e.pageWidth / e.cellW
        val rows = e.pageHeight / e.cellH
        val remW = e.pageWidth % e.cellW
        val remH = e.pageHeight % e.cellH
        val needPad = remW > 0 || remH > 0
        val symmetricPad = remW > 0 && remH > 0
        val wideRemainder = remW > e.cellW / 2 || remH > e.cellH / 2
        if (wideRemainder) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                wideRemainderCount = stats.wideRemainderCount + 1,
            )
            lastMark = GridMark.WIDE_REMAINDER
            lastHint = "brocadegrid-wide-remainder"
            reasonCode = 0
            state = GridResolution(
                reason = GridReason.WIDE_REMAINDER,
                messageKey = "brocadegrid-wide-remainder",
                adviceKey = "brocadegrid-advice-adjust-cell",
                resolved = false,
                pageWidth = e.pageWidth,
                pageHeight = e.pageHeight,
                cellW = e.cellW,
                cellH = e.cellH,
                cols = cols,
                rows = rows,
                remW = remW,
                remH = remH,
                needPad = needPad,
                symmetricPad = symmetricPad,
                wideRemainder = true,
            )
            stage = GridStage.Degraded
            return state
        }
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            padCount = if (needPad) stats.padCount + 1 else stats.padCount,
        )
        lastMark = GridMark.READY
        lastHint = ""
        reasonCode = 0
        state = GridResolution(
            reason = GridReason.READY,
            messageKey = "brocadegrid-ready",
            adviceKey = if (needPad) "brocadegrid-advice-pad-edge" else "brocadegrid-advice-none",
            resolved = true,
            pageWidth = e.pageWidth,
            pageHeight = e.pageHeight,
            cellW = e.cellW,
            cellH = e.cellH,
            cols = cols,
            rows = rows,
            remW = remW,
            remH = remH,
            needPad = needPad,
            symmetricPad = symmetricPad,
            wideRemainder = false,
        )
        stage = GridStage.Ready
        return state
    }

    private fun onReset(): GridResolution {
        state = blankState()
        stage = GridStage.Empty
        reasonCode = 0
        lastMark = GridMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_CELL_ZERO = 2

        private fun blankState() = GridResolution(
            reason = GridReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            pageWidth = 0,
            pageHeight = 0,
            cellW = 0,
            cellH = 0,
            cols = 0,
            rows = 0,
            remW = 0,
            remH = 0,
            needPad = false,
            symmetricPad = false,
            wideRemainder = false,
        )
    }
}
