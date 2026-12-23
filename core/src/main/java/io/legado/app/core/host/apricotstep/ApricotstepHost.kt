package io.legado.app.core.host.apricotstep

/**
 * 杏花纹排布间距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、枝长、花径 ≥0 合法，负值落 Failed；花数为零落 COUNT_ZERO，花径为零落 DIAMETER_ZERO，
 * 枝长为零落 LENGTH_ZERO；每花节距 = 枝长 / 花数（整数商，除法前先判花数为零）；末花余长 = 枝长 - 节距 × 花数；
 * 节距 < 花径判过密落 Degraded，建议花数按花径反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class ApricotstepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        branchLength = 0,
        flowerDiameter = 0,
        spacing = 0,
        trailing = 0,
        crowded = false,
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
    var stats: ApricotstepStats = ApricotstepStats.Empty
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
            lastHint = "apricotstep-invalid-input"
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
            lastHint = "apricotstep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO,
                messageKey = "apricotstep-count-zero",
                adviceKey = "apricotstep-advice-set-count",
                resolved = false,
                flowerCount = 0,
                branchLength = e.branchLength,
                flowerDiameter = e.flowerDiameter,
                spacing = 0,
                trailing = 0,
                crowded = true,
                advisedCount = DEFAULT_FLOWER_COUNT,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = StepMark.DIAMETER_ZERO
            lastHint = "apricotstep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAMETER_ZERO,
                messageKey = "apricotstep-diameter-zero",
                adviceKey = "apricotstep-advice-set-diameter",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                flowerDiameter = 0,
                spacing = e.branchLength / e.flowerCount,
                trailing = e.branchLength - (e.branchLength / e.flowerCount) * e.flowerCount,
                crowded = false,
                advisedCount = e.flowerCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.branchLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                lengthZeroCount = stats.lengthZeroCount + 1,
            )
            lastMark = StepMark.LENGTH_ZERO
            lastHint = "apricotstep-length-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.LENGTH_ZERO,
                messageKey = "apricotstep-length-zero",
                adviceKey = "apricotstep-advice-set-length",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = 0,
                flowerDiameter = e.flowerDiameter,
                spacing = 0,
                trailing = 0,
                crowded = true,
                advisedCount = e.flowerCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.branchLength / e.flowerCount
        val trailing = e.branchLength - spacing * e.flowerCount
        val crowded = spacing < e.flowerDiameter
        val advisedCount = if (crowded) {
            val back = e.branchLength / e.flowerDiameter
            if (back < 1) 1 else back
        } else {
            e.flowerCount
        }
        if (crowded) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdedCount = stats.crowdedCount + 1,
            )
            lastMark = StepMark.CROWDED
            lastHint = "apricotstep-crowded"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CROWDED,
                messageKey = "apricotstep-crowded",
                adviceKey = "apricotstep-advice-reduce-flowers",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                flowerDiameter = e.flowerDiameter,
                spacing = spacing,
                trailing = trailing,
                crowded = true,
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
            messageKey = "apricotstep-ready",
            adviceKey = "apricotstep-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            branchLength = e.branchLength,
            flowerDiameter = e.flowerDiameter,
            spacing = spacing,
            trailing = trailing,
            crowded = false,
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
            flowerCount = 0,
            branchLength = 0,
            flowerDiameter = 0,
            spacing = 0,
            trailing = 0,
            crowded = false,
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
        const val DEFAULT_FLOWER_COUNT = 5
    }
}
