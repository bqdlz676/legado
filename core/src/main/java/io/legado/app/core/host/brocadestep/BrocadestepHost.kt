package io.legado.app.core.host.brocadestep

// 单元净空状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。

class BrocadestepHost {

    /** 当前净空结论（不可变，外部只读）。 */
    var state: StepResolution = blankState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrocadestepStats = BrocadestepStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun suggestedLineW(cellSide: Int): Int {
        if (cellSide <= MIN_SIDE_FOR_LINE) return 0
        return (cellSide - MIN_SIDE_FOR_LINE) / 2
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.cellSide < 0 || e.lineW < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "brocadestep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.lineW == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "brocadestep-line-zero"
            reasonCode = CODE_LINE_ZERO
            stage = StepStage.Failed
            return state
        }
        if (e.cellSide == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.CELL_ZERO
            lastHint = "brocadestep-cell-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CELL_ZERO,
                messageKey = "brocadestep-cell-zero",
                adviceKey = "brocadestep-advice-set-cell",
                resolved = false,
                cellSide = 0,
                lineW = e.lineW,
                netClearance = 0,
                mushy = true,
                suggestedLineW = 0,
                sides = SIDE_COUNT,
            )
            stage = StepStage.Empty
            return state
        }
        val net = e.cellSide - SIDE_COUNT * e.lineW
        val suggest = suggestedLineW(e.cellSide)
        if (net < 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                overrunCount = stats.overrunCount + 1,
            )
            lastMark = StepMark.OVERRUN
            lastHint = "brocadestep-overrun"
            reasonCode = CODE_OVERRUN
            state = StepResolution(
                reason = StepReason.OVERRUN,
                messageKey = "brocadestep-overrun",
                adviceKey = "brocadestep-advice-thin-line",
                resolved = false,
                cellSide = e.cellSide,
                lineW = e.lineW,
                netClearance = net,
                mushy = true,
                suggestedLineW = suggest,
                sides = SIDE_COUNT,
            )
            stage = StepStage.Failed
            return state
        }
        val mushy = net < MIN_NET
        if (mushy) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                mushyCount = stats.mushyCount + 1,
            )
            lastMark = StepMark.MUSHY
            lastHint = "brocadestep-mushy"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.MUSHY,
                messageKey = "brocadestep-mushy",
                adviceKey = "brocadestep-advice-narrow-line",
                resolved = false,
                cellSide = e.cellSide,
                lineW = e.lineW,
                netClearance = net,
                mushy = true,
                suggestedLineW = suggest,
                sides = SIDE_COUNT,
            )
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "brocadestep-ready",
            adviceKey = "brocadestep-advice-none",
            resolved = true,
            cellSide = e.cellSide,
            lineW = e.lineW,
            netClearance = net,
            mushy = false,
            suggestedLineW = suggest,
            sides = SIDE_COUNT,
        )
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = blankState()
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_LINE_ZERO = 2
        const val CODE_OVERRUN = 3
        const val MIN_NET = 2
        const val MIN_SIDE_FOR_LINE = 2
        const val SIDE_COUNT = 2

        private fun blankState() = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            cellSide = 0,
            lineW = 0,
            netClearance = 0,
            mushy = false,
            suggestedLineW = 0,
            sides = SIDE_COUNT,
        )
    }
}
