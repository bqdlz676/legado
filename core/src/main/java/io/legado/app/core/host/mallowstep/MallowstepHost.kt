package io.legado.app.core.host.mallowstep

/**
 * 葵纹花层配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、叶距、花径 ≥0 合法，花数必须 >0，负值落 Failed；叶距为零落 Empty；
 * 层高 = 叶距 / 花数（整数商，除法前先判花数为零）；末花余 = 叶距 % 花数；
 * 层高 < 花径判需减花，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class MallowstepHost {

    /** 当前花层结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        leafSpacing = 0,
        flowerDiameter = 0,
        layerHeight = 0,
        lastRemainder = 0,
        needReduce = false,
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
    var stats: MallowstepStats = MallowstepStats.Empty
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
        if (e.flowerCount < 0 || e.leafSpacing < 0 || e.flowerDiameter < 0 || e.flowerCount == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "mallowstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.leafSpacing == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.NO_SPACE
            lastHint = "mallowstep-no-space"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.NO_SPACE,
                messageKey = "mallowstep-no-space",
                adviceKey = "mallowstep-advice-set-spacing",
                resolved = false,
                flowerCount = e.flowerCount,
                leafSpacing = 0,
                flowerDiameter = e.flowerDiameter,
                layerHeight = 0,
                lastRemainder = 0,
                needReduce = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val layerHeight = e.leafSpacing / e.flowerCount
        val lastRemainder = e.leafSpacing % e.flowerCount
        val needReduce = layerHeight < e.flowerDiameter
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdCount = stats.crowdCount + 1,
            )
            lastMark = StepMark.TOO_CROWDED
            lastHint = "mallowstep-too-crowded"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_CROWDED,
                messageKey = "mallowstep-too-crowded",
                adviceKey = "mallowstep-advice-reduce-flowers",
                resolved = false,
                flowerCount = e.flowerCount,
                leafSpacing = e.leafSpacing,
                flowerDiameter = e.flowerDiameter,
                layerHeight = layerHeight,
                lastRemainder = lastRemainder,
                needReduce = true,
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
            messageKey = "mallowstep-ready",
            adviceKey = "mallowstep-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            leafSpacing = e.leafSpacing,
            flowerDiameter = e.flowerDiameter,
            layerHeight = layerHeight,
            lastRemainder = lastRemainder,
            needReduce = false,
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
            leafSpacing = 0,
            flowerDiameter = 0,
            layerHeight = 0,
            lastRemainder = 0,
            needReduce = false,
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
