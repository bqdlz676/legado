package io.legado.app.core.host.pearstep

/**
 * 梨花纹压印枝上布花状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、枝距、花径 ≥0 合法，负值落 Failed；花数为零/花径为零落 Empty；
 * 每花节距 = 枝距 / 花数（整数商，除法前先判花数为零）；末花余距 = 枝距 % 花数；
 * 节距 < 花径判过密需减花落 Degraded；建议花数取枝距 / 花径的整商，正常态维持现状；
 * nowMs 仅入参透传，不取系统时钟。
 */
class PearstepHost {

    /** 当前布花结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        branchLength = 0,
        flowerDiameter = 0,
        spacing = 0,
        remainder = 0,
        needReduce = false,
        suggestedCount = 0,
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
    var stats: PearstepStats = PearstepStats.Empty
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
        if (e.flowerCount < 0 || e.branchLength < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "pearstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = StepMark.COUNT_ZERO
            lastHint = "pearstep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO,
                messageKey = "pearstep-count-zero",
                adviceKey = "pearstep-advice-set-flowers",
                resolved = false,
                flowerCount = 0,
                branchLength = e.branchLength,
                flowerDiameter = e.flowerDiameter,
                spacing = 0,
                remainder = 0,
                needReduce = true,
                suggestedCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diamZeroCount = stats.diamZeroCount + 1,
            )
            lastMark = StepMark.DIAM_ZERO
            lastHint = "pearstep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAM_ZERO,
                messageKey = "pearstep-diameter-zero",
                adviceKey = "pearstep-advice-check-diameter",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                flowerDiameter = 0,
                spacing = e.branchLength / e.flowerCount,
                remainder = e.branchLength % e.flowerCount,
                needReduce = false,
                suggestedCount = e.flowerCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.branchLength / e.flowerCount
        val remainder = e.branchLength % e.flowerCount
        val needReduce = spacing < e.flowerDiameter
        val suggestedCount = if (needReduce) {
            e.branchLength / e.flowerDiameter
        } else {
            e.flowerCount
        }
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = StepMark.REDUCE
            lastHint = "pearstep-reduce"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.REDUCE,
                messageKey = "pearstep-reduce",
                adviceKey = "pearstep-advice-reduce-flowers",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                flowerDiameter = e.flowerDiameter,
                spacing = spacing,
                remainder = remainder,
                needReduce = true,
                suggestedCount = suggestedCount,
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
            messageKey = "pearstep-ready",
            adviceKey = "pearstep-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            branchLength = e.branchLength,
            flowerDiameter = e.flowerDiameter,
            spacing = spacing,
            remainder = remainder,
            needReduce = false,
            suggestedCount = suggestedCount,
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
            flowerCount = 0,
            branchLength = 0,
            flowerDiameter = 0,
            spacing = 0,
            remainder = 0,
            needReduce = false,
            suggestedCount = 0,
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
    }
}
