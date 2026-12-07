package io.legado.app.core.host.knotweedstep

/**
 * 蓼穗纹穗距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：穗数、本宽 ≥0 合法，负值落 Failed；穗数为零落 Empty；本宽为零落 Empty；
 * 间距 = 本宽 / 穗数，减穗判定间距 < 6，边界等于 6 不判紧；
 * 末穗余宽 = 本宽 - 穗数 * 间距。除法前先判穗数为零；nowMs 仅入参透传。
 */
class KnotweedstepHost {

    /** 当前穗距结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        earCount = 0,
        panelWidth = 0,
        spacing = 0,
        remainder = 0,
        needReduce = false,
        capturedAt = 0L,
    )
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
    var stats: KnotweedstepStats = KnotweedstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.earCount < 0 || e.panelWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "knotweedstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.earCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.EMPTY
            lastHint = "knotweedstep-no-ear"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.NO_EAR,
                messageKey = "knotweedstep-no-ear",
                adviceKey = "knotweedstep-advice-set-ear",
                resolved = false,
                earCount = 0,
                panelWidth = e.panelWidth,
                spacing = 0,
                remainder = 0,
                needReduce = false,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.panelWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.EMPTY
            lastHint = "knotweedstep-no-width"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.NO_WIDTH,
                messageKey = "knotweedstep-no-width",
                adviceKey = "knotweedstep-advice-set-width",
                resolved = false,
                earCount = e.earCount,
                panelWidth = 0,
                spacing = 0,
                remainder = 0,
                needReduce = false,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.panelWidth / e.earCount
        val remainder = e.panelWidth - e.earCount * spacing
        val needReduce = spacing < TIGHT_SPACING
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = StepMark.TIGHT
            lastHint = "knotweedstep-tight"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TIGHT,
                messageKey = "knotweedstep-tight",
                adviceKey = "knotweedstep-advice-cut-ear",
                resolved = false,
                earCount = e.earCount,
                panelWidth = e.panelWidth,
                spacing = spacing,
                remainder = remainder,
                needReduce = true,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "knotweedstep-ready",
            adviceKey = "knotweedstep-advice-none",
            resolved = true,
            earCount = e.earCount,
            panelWidth = e.panelWidth,
            spacing = spacing,
            remainder = remainder,
            needReduce = false,
            capturedAt = e.nowMs,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            earCount = 0,
            panelWidth = 0,
            spacing = 0,
            remainder = 0,
            needReduce = false,
            capturedAt = 0L,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val TIGHT_SPACING = 6
    }
}
