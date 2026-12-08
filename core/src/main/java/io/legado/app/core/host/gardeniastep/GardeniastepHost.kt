package io.legado.app.core.host.gardeniastep

/**
 * 栀子纹圈层排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：圈径、圈数 ≥0 合法，负值落 Failed；圈数为零落 COUNT_ZERO，圈径为零落 DIAMETER_ZERO；
 * 每圈瓣数 = 圈径 / 瓣径格（整数商，除数为常量非零）；总瓣数 = 每圈瓣数 × 圈数；
 * 圈数 >2 判需限圈落 Degraded，建议圈数回上限 2；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class GardeniastepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        ringDiameter = 0,
        ringCount = 0,
        petalsPerRing = 0,
        totalPetals = 0,
        needCap = false,
        advisedRings = 0,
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
    var stats: GardeniastepStats = GardeniastepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；排布结论在此收口，避免旁路直接改状态。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.ringDiameter < 0 || e.ringCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "gardeniastep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.ringCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = StepMark.COUNT_ZERO
            lastHint = "gardeniastep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO,
                messageKey = "gardeniastep-count-zero",
                adviceKey = "gardeniastep-advice-set-count",
                resolved = false,
                ringDiameter = e.ringDiameter,
                ringCount = 0,
                petalsPerRing = 0,
                totalPetals = 0,
                needCap = true,
                advisedRings = RING_CAP,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.ringDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = StepMark.DIAMETER_ZERO
            lastHint = "gardeniastep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAMETER_ZERO,
                messageKey = "gardeniastep-diameter-zero",
                adviceKey = "gardeniastep-advice-set-diameter",
                resolved = false,
                ringDiameter = 0,
                ringCount = e.ringCount,
                petalsPerRing = 0,
                totalPetals = 0,
                needCap = false,
                advisedRings = e.ringCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val petalsPerRing = e.ringDiameter / PETAL_UNIT
        val totalPetals = petalsPerRing * e.ringCount
        val needCap = e.ringCount > RING_CAP
        val advisedRings = if (needCap) RING_CAP else e.ringCount
        if (needCap) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                capCount = stats.capCount + 1,
            )
            lastMark = StepMark.TOO_MANY_RINGS
            lastHint = "gardeniastep-too-many-rings"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_MANY_RINGS,
                messageKey = "gardeniastep-too-many-rings",
                adviceKey = "gardeniastep-advice-cap-rings",
                resolved = false,
                ringDiameter = e.ringDiameter,
                ringCount = e.ringCount,
                petalsPerRing = petalsPerRing,
                totalPetals = totalPetals,
                needCap = true,
                advisedRings = advisedRings,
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
            messageKey = "gardeniastep-ready",
            adviceKey = "gardeniastep-advice-none",
            resolved = true,
            ringDiameter = e.ringDiameter,
            ringCount = e.ringCount,
            petalsPerRing = petalsPerRing,
            totalPetals = totalPetals,
            needCap = false,
            advisedRings = advisedRings,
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
            ringDiameter = 0,
            ringCount = 0,
            petalsPerRing = 0,
            totalPetals = 0,
            needCap = false,
            advisedRings = 0,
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
        const val PETAL_UNIT = 20
        const val RING_CAP = 2
    }
}
