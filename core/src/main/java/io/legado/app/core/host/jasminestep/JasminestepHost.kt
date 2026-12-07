package io.legado.app.core.host.jasminestep

/**
 * 迎春纹排布间距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花枝数、本宽 ≥0 合法，负值落 Failed；花枝数为零落 COUNT_ZERO，本宽为零落 WIDTH_ZERO；
 * 每枝间距 = 本宽 / 花枝数（整数商，除法前先判花枝数为零）；末枝余宽 = 本宽 - 间距 × 花枝数；
 * 间距 < 6 判需减枝落 Degraded，建议花枝数按间距界反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class JasminestepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        branchCount = 0,
        panelWidth = 0,
        branchGap = 0,
        trailing = 0,
        needReduce = false,
        advisedBranches = 0,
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
    var stats: JasminestepStats = JasminestepStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.branchCount < 0 || e.panelWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "jasminestep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.branchCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, countZeroCount = stats.countZeroCount + 1)
            lastMark = StepMark.COUNT_ZERO
            lastHint = "jasminestep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO,
                messageKey = "jasminestep-count-zero",
                adviceKey = "jasminestep-advice-set-branches",
                resolved = false,
                branchCount = 0,
                panelWidth = e.panelWidth,
                branchGap = 0,
                trailing = 0,
                needReduce = true,
                advisedBranches = DEFAULT_BRANCH_COUNT,
            )
            stage = StepStage.Empty
            return state
        }
        if (e.panelWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, widthZeroCount = stats.widthZeroCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "jasminestep-width-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.WIDTH_ZERO,
                messageKey = "jasminestep-width-zero",
                adviceKey = "jasminestep-advice-set-width",
                resolved = false,
                branchCount = e.branchCount,
                panelWidth = 0,
                branchGap = 0,
                trailing = 0,
                needReduce = false,
                advisedBranches = e.branchCount,
            )
            stage = StepStage.Empty
            return state
        }
        val branchGap = e.panelWidth / e.branchCount
        val trailing = e.panelWidth - branchGap * e.branchCount
        val needReduce = branchGap < GAP_BOUND
        val advisedBranches = if (needReduce) {
            val back = e.panelWidth / GAP_BOUND
            if (back < 1) 1 else back
        } else {
            e.branchCount
        }
        if (needReduce) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, reduceCount = stats.reduceCount + 1)
            lastMark = StepMark.TOO_DENSE
            lastHint = "jasminestep-too-dense"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_DENSE,
                messageKey = "jasminestep-too-dense",
                adviceKey = "jasminestep-advice-reduce-branches",
                resolved = false,
                branchCount = e.branchCount,
                panelWidth = e.panelWidth,
                branchGap = branchGap,
                trailing = trailing,
                needReduce = true,
                advisedBranches = advisedBranches,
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
            messageKey = "jasminestep-ready",
            adviceKey = "jasminestep-advice-none",
            resolved = true,
            branchCount = e.branchCount,
            panelWidth = e.panelWidth,
            branchGap = branchGap,
            trailing = trailing,
            needReduce = false,
            advisedBranches = advisedBranches,
        )
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            branchCount = 0,
            panelWidth = 0,
            branchGap = 0,
            trailing = 0,
            needReduce = false,
            advisedBranches = 0,
        )
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val GAP_BOUND = 6
        const val DEFAULT_BRANCH_COUNT = 5
    }
}
