package io.legado.app.core.host.narcissusstep

/**
 * 水仙纹花茎分层状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、茎高、花径 ≥0 合法，负值落 Failed；花数为零落 FLOWER_ZERO，茎高为零落 STEM_ZERO，
 * 花径为零落 DIAMETER_ZERO；每花层高 = 茎高 / 花数（整数商，除法前先判花数为零）；末花余高 = 茎高 % 花数；
 * 层高 < 花径判不足需减花，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class NarcissusstepHost {

    /** 当前分层结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        stemHeight = 0,
        flowerDiameter = 0,
        layerHeight = 0,
        tailHeight = 0,
        needReduce = false,
        advisedFlowerCount = 0,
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
    var stats: NarcissusstepStats = NarcissusstepStats.Empty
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
        if (e.flowerCount < 0 || e.stemHeight < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "narcissusstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = StepMark.FLOWER_ZERO
            lastHint = "narcissusstep-flower-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.FLOWER_ZERO,
                messageKey = "narcissusstep-flower-zero",
                adviceKey = "narcissusstep-advice-set-count",
                resolved = false,
                flowerCount = 0,
                stemHeight = e.stemHeight,
                flowerDiameter = e.flowerDiameter,
                layerHeight = 0,
                tailHeight = 0,
                needReduce = true,
                advisedFlowerCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.stemHeight == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                stemZeroCount = stats.stemZeroCount + 1,
            )
            lastMark = StepMark.STEM_ZERO
            lastHint = "narcissusstep-stem-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.STEM_ZERO,
                messageKey = "narcissusstep-stem-zero",
                adviceKey = "narcissusstep-advice-set-stem",
                resolved = false,
                flowerCount = e.flowerCount,
                stemHeight = 0,
                flowerDiameter = e.flowerDiameter,
                layerHeight = 0,
                tailHeight = 0,
                needReduce = false,
                advisedFlowerCount = 0,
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
            lastHint = "narcissusstep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAMETER_ZERO,
                messageKey = "narcissusstep-diameter-zero",
                adviceKey = "narcissusstep-advice-set-diameter",
                resolved = false,
                flowerCount = e.flowerCount,
                stemHeight = e.stemHeight,
                flowerDiameter = 0,
                layerHeight = 0,
                tailHeight = 0,
                needReduce = false,
                advisedFlowerCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val layerHeight = e.stemHeight / e.flowerCount
        val tailHeight = e.stemHeight % e.flowerCount
        val needReduce = layerHeight < e.flowerDiameter
        val rawAdvised = if (needReduce) e.stemHeight / e.flowerDiameter else e.flowerCount
        val advisedFlowerCount = if (rawAdvised < ADVISED_FLOOR) ADVISED_FLOOR else rawAdvised
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = StepMark.TOO_CROWDED
            lastHint = "narcissusstep-too-crowded"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_CROWDED,
                messageKey = "narcissusstep-too-crowded",
                adviceKey = "narcissusstep-advice-reduce-count",
                resolved = false,
                flowerCount = e.flowerCount,
                stemHeight = e.stemHeight,
                flowerDiameter = e.flowerDiameter,
                layerHeight = layerHeight,
                tailHeight = tailHeight,
                needReduce = true,
                advisedFlowerCount = advisedFlowerCount,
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
            messageKey = "narcissusstep-ready",
            adviceKey = "narcissusstep-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            stemHeight = e.stemHeight,
            flowerDiameter = e.flowerDiameter,
            layerHeight = layerHeight,
            tailHeight = tailHeight,
            needReduce = false,
            advisedFlowerCount = advisedFlowerCount,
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
            stemHeight = 0,
            flowerDiameter = 0,
            layerHeight = 0,
            tailHeight = 0,
            needReduce = false,
            advisedFlowerCount = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 第 index 花（零起）的层高偏移；下标为负按零起算。 */
    fun layerOffsetAt(index: Int): Int = index.coerceAtLeast(0) * state.layerHeight

    companion object {
        /** 建议花数下限：茎高再短也至少保留一花。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
