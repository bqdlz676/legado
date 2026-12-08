package io.legado.app.core.host.brocadeblank

// 空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。

class BrocadeblankHost {

    /** 当前空态结论（不可变，外部只读）。 */
    var state: BlankResolution = blankState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrocadeblankStats = BrocadeblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.cellSide < 0 || e.pageWidth < 0 || e.pageHeight < 0 || e.lineW < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "brocadeblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.pageWidth == 0 || e.pageHeight == 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                pageInvalidCount = stats.pageInvalidCount + 1,
            )
            lastMark = BlankMark.PAGE_INVALID
            lastHint = "brocadeblank-page-invalid"
            reasonCode = CODE_PAGE_INVALID
            state = BlankResolution(
                reason = BlankReason.PAGE_INVALID,
                messageKey = "brocadeblank-page-invalid",
                adviceKey = "brocadeblank-advice-set-page",
                resolved = false,
                cellSide = e.cellSide,
                pageWidth = e.pageWidth,
                pageHeight = e.pageHeight,
                lineW = e.lineW,
                cellZero = false,
                pageInvalid = true,
                lineZero = false,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.cellSide == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                cellZeroCount = stats.cellZeroCount + 1,
            )
            lastMark = BlankMark.CELL_ZERO
            lastHint = "brocadeblank-cell-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.CELL_ZERO,
                messageKey = "brocadeblank-cell-zero",
                adviceKey = "brocadeblank-advice-set-cell",
                resolved = false,
                cellSide = 0,
                pageWidth = e.pageWidth,
                pageHeight = e.pageHeight,
                lineW = e.lineW,
                cellZero = true,
                pageInvalid = false,
                lineZero = false,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.lineW == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                lineZeroCount = stats.lineZeroCount + 1,
            )
            lastMark = BlankMark.LINE_ZERO
            lastHint = "brocadeblank-line-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.LINE_ZERO,
                messageKey = "brocadeblank-line-zero",
                adviceKey = "brocadeblank-advice-set-line",
                resolved = false,
                cellSide = e.cellSide,
                pageWidth = e.pageWidth,
                pageHeight = e.pageHeight,
                lineW = 0,
                cellZero = false,
                pageInvalid = false,
                lineZero = true,
            )
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "brocadeblank-ready",
            adviceKey = "brocadeblank-advice-none",
            resolved = true,
            cellSide = e.cellSide,
            pageWidth = e.pageWidth,
            pageHeight = e.pageHeight,
            lineW = e.lineW,
            cellZero = false,
            pageInvalid = false,
            lineZero = false,
        )
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = blankState()
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_PAGE_INVALID = 2

        private fun blankState() = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            cellSide = 0,
            pageWidth = 0,
            pageHeight = 0,
            lineW = 0,
            cellZero = false,
            pageInvalid = false,
            lineZero = false,
        )
    }
}
