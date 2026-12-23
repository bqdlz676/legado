package io.legado.app.core.host.chrysopetal

/**
 * 菊瓣纹瓣位配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；瓣数为零落 COUNT_ZERO，花径为零落 DIAMETER_ZERO；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；瓣宽 = 花径 / 瓣数（整数商）；
 * 每瓣角 <15 度判需减瓣，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class ChrysopetalHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: PetalResolution = PetalResolution(
        reason = PetalReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        perPetalAngle = 0,
        petalWidth = 0,
        needReduce = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: PetalStage = PetalStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PetalMark = PetalMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChrysopetalStats = ChrysopetalStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: PetalEvent): PetalResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PetalEvent.Inspect -> onInspect(event)
            PetalEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: PetalEvent.Inspect): PetalResolution {
        if (e.petalCount < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PetalMark.INVALID
            lastHint = "chrysopetal-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = PetalStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = PetalMark.COUNT_ZERO
            lastHint = "chrysopetal-count-zero"
            reasonCode = 0
            state = PetalResolution(
                reason = PetalReason.COUNT_ZERO,
                messageKey = "chrysopetal-count-zero",
                adviceKey = "chrysopetal-advice-set-count",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = 0,
                petalWidth = 0,
                needReduce = true,
            )
            configured = true
            stage = PetalStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = PetalMark.DIAMETER_ZERO
            lastHint = "chrysopetal-diameter-zero"
            reasonCode = 0
            state = PetalResolution(
                reason = PetalReason.DIAMETER_ZERO,
                messageKey = "chrysopetal-diameter-zero",
                adviceKey = "chrysopetal-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                perPetalAngle = ANGLE_FULL / e.petalCount,
                petalWidth = 0,
                needReduce = false,
            )
            configured = true
            stage = PetalStage.Empty
            return state
        }
        val perPetalAngle = ANGLE_FULL / e.petalCount
        val petalWidth = e.flowerDiameter / e.petalCount
        val needReduce = perPetalAngle < ANGLE_MIN
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = PetalMark.TOO_MANY
            lastHint = "chrysopetal-too-many"
            reasonCode = 0
            state = PetalResolution(
                reason = PetalReason.TOO_MANY,
                messageKey = "chrysopetal-too-many",
                adviceKey = "chrysopetal-advice-reduce-count",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = perPetalAngle,
                petalWidth = petalWidth,
                needReduce = true,
            )
            configured = true
            stage = PetalStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = PetalMark.READY
        lastHint = ""
        reasonCode = 0
        state = PetalResolution(
            reason = PetalReason.READY,
            messageKey = "chrysopetal-ready",
            adviceKey = "chrysopetal-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            perPetalAngle = perPetalAngle,
            petalWidth = petalWidth,
            needReduce = false,
        )
        configured = true
        stage = PetalStage.Ready
        return state
    }

    private fun onReset(): PetalResolution {
        state = PetalResolution(
            reason = PetalReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            petalCount = 0,
            flowerDiameter = 0,
            perPetalAngle = 0,
            petalWidth = 0,
            needReduce = false,
        )
        configured = false
        stage = PetalStage.Empty
        reasonCode = 0
        lastMark = PetalMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val ANGLE_FULL = 360
        const val ANGLE_MIN = 15
    }
}
