package io.legado.app.core.host.lilacstep

/**
 * 丁香纹花序排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花序数、本宽 ≥0 合法，花序数必须 >0，负值落 Failed；本宽为零落 Empty；
 * 间距 = 本宽 / 花序数（整数商），末序余宽 = 本宽 % 花序数，除法前先判花序数为零；
 * 间距 < 基准间距 6 判需减序，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class LilacstepHost {

    /** 当前花序结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        racemeCount = 0,
        panelWidth = 0,
        spacing = 0,
        remainder = 0,
        reduceRacemes = false,
        minSpacing = MIN_SPACING,
        advisedCount = 0,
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
    var stats: LilacstepStats = LilacstepStats.Empty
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
        if (e.racemeCount < 0 || e.panelWidth < 0 || e.racemeCount == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "lilacstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.panelWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "lilacstep-width-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.WIDTH_ZERO,
                messageKey = "lilacstep-width-zero",
                adviceKey = "lilacstep-advice-set-width",
                resolved = false,
                racemeCount = e.racemeCount,
                panelWidth = 0,
                spacing = 0,
                remainder = 0,
                reduceRacemes = false,
                minSpacing = MIN_SPACING,
                advisedCount = e.racemeCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.panelWidth / e.racemeCount
        val remainder = e.panelWidth % e.racemeCount
        val reduceRacemes = spacing < MIN_SPACING
        val advisedCount = if (reduceRacemes) e.panelWidth / MIN_SPACING else e.racemeCount
        if (reduceRacemes) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdedCount = stats.crowdedCount + 1,
            )
            lastMark = StepMark.CROWDED
            lastHint = "lilacstep-reduce-racemes"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CROWDED,
                messageKey = "lilacstep-reduce-racemes",
                adviceKey = "lilacstep-advice-cut-raceme",
                resolved = false,
                racemeCount = e.racemeCount,
                panelWidth = e.panelWidth,
                spacing = spacing,
                remainder = remainder,
                reduceRacemes = true,
                minSpacing = MIN_SPACING,
                advisedCount = advisedCount,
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
            messageKey = "lilacstep-ready",
            adviceKey = "lilacstep-advice-none",
            resolved = true,
            racemeCount = e.racemeCount,
            panelWidth = e.panelWidth,
            spacing = spacing,
            remainder = remainder,
            reduceRacemes = false,
            minSpacing = MIN_SPACING,
            advisedCount = advisedCount,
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
            racemeCount = 0,
            panelWidth = 0,
            spacing = 0,
            remainder = 0,
            reduceRacemes = false,
            minSpacing = MIN_SPACING,
            advisedCount = 0,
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
        const val MIN_SPACING = 6
    }
}
