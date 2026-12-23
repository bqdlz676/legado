package io.legado.app.core.host.apricotform

/**
 * 杏花纹花形配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；瓣数为零落 PETAL_ZERO，花径为零落 DIAMETER_ZERO；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；瓣宽 = 花径 / 瓣数；
 * 每瓣角 < 36 度判需减瓣落 Degraded，建议瓣数按角界反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class ApricotformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        perPetalAngle = 0,
        petalWidth = 0,
        needReduce = false,
        baseSpan = BASE_SPAN,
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
    var stats: ApricotformStats = ApricotformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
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
            lastHint = "apricotform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                petalZeroCount = stats.petalZeroCount + 1,
            )
            lastMark = FormMark.PETAL_ZERO
            lastHint = "apricotform-petal-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.PETAL_ZERO,
                messageKey = "apricotform-petal-zero",
                adviceKey = "apricotform-advice-set-petals",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = 0,
                petalWidth = 0,
                needReduce = true,
                baseSpan = BASE_SPAN,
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
            lastHint = "apricotform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "apricotform-diameter-zero",
                adviceKey = "apricotform-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                perPetalAngle = BASE_SPAN / e.petalCount,
                petalWidth = 0,
                needReduce = false,
                baseSpan = BASE_SPAN,
                advisedCount = e.petalCount,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val perPetalAngle = BASE_SPAN / e.petalCount
        val petalWidth = e.flowerDiameter / e.petalCount
        val needReduce = perPetalAngle < ANGLE_BOUND
        val advisedCount = if (needReduce) {
            val back = BASE_SPAN / ANGLE_BOUND
            if (back < 1) 1 else back
        } else {
            e.petalCount
        }
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                narrowCount = stats.narrowCount + 1,
            )
            lastMark = FormMark.TOO_NARROW
            lastHint = "apricotform-too-narrow"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_NARROW,
                messageKey = "apricotform-too-narrow",
                adviceKey = "apricotform-advice-reduce-petals",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = perPetalAngle,
                petalWidth = petalWidth,
                needReduce = true,
                baseSpan = BASE_SPAN,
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
            messageKey = "apricotform-ready",
            adviceKey = "apricotform-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            perPetalAngle = perPetalAngle,
            petalWidth = petalWidth,
            needReduce = false,
            baseSpan = BASE_SPAN,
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
            petalWidth = 0,
            needReduce = false,
            baseSpan = BASE_SPAN,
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
        const val BASE_SPAN = 360
        const val ANGLE_BOUND = 36
        const val DEFAULT_PETAL_COUNT = 6
    }
}
