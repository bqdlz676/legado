package io.legado.app.core.host.gardeniaform

/**
 * 栀子纹瓣位配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；瓣数为零落 COUNT_ZERO，花径为零落 DIAMETER_ZERO；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；瓣长 = 花径 / 2；
 * 每瓣角 <30 度判需减瓣落 Degraded，建议瓣数回六出；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class GardeniaformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        perPetalAngle = 0,
        petalLength = 0,
        needReduce = false,
        defaultCount = DEFAULT_PETAL_COUNT,
        advisedCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GardeniaformStats = GardeniaformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；配比结论在此收口，避免旁路直接改状态。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.petalCount < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "gardeniaform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = FormMark.COUNT_ZERO
            lastHint = "gardeniaform-count-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.COUNT_ZERO,
                messageKey = "gardeniaform-count-zero",
                adviceKey = "gardeniaform-advice-set-count",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = 0,
                petalLength = 0,
                needReduce = true,
                defaultCount = DEFAULT_PETAL_COUNT,
                advisedCount = DEFAULT_PETAL_COUNT,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = FormMark.DIAMETER_ZERO
            lastHint = "gardeniaform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "gardeniaform-diameter-zero",
                adviceKey = "gardeniaform-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                perPetalAngle = ANGLE_FULL / e.petalCount,
                petalLength = 0,
                needReduce = false,
                defaultCount = DEFAULT_PETAL_COUNT,
                advisedCount = e.petalCount,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val perPetalAngle = ANGLE_FULL / e.petalCount
        val petalLength = e.flowerDiameter / 2
        val needReduce = perPetalAngle < ANGLE_MIN
        val advisedCount = if (needReduce) DEFAULT_PETAL_COUNT else e.petalCount
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = FormMark.TOO_MANY
            lastHint = "gardeniaform-too-many"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_MANY,
                messageKey = "gardeniaform-too-many",
                adviceKey = "gardeniaform-advice-reduce-count",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = perPetalAngle,
                petalLength = petalLength,
                needReduce = true,
                defaultCount = DEFAULT_PETAL_COUNT,
                advisedCount = advisedCount,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "gardeniaform-ready",
            adviceKey = "gardeniaform-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            perPetalAngle = perPetalAngle,
            petalLength = petalLength,
            needReduce = false,
            defaultCount = DEFAULT_PETAL_COUNT,
            advisedCount = advisedCount,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            petalCount = 0,
            flowerDiameter = 0,
            perPetalAngle = 0,
            petalLength = 0,
            needReduce = false,
            defaultCount = DEFAULT_PETAL_COUNT,
            advisedCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val ANGLE_FULL = 360
        const val ANGLE_MIN = 30
        const val DEFAULT_PETAL_COUNT = 6
    }
}
