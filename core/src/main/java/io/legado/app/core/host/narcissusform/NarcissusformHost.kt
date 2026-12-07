package io.legado.app.core.host.narcissusform

/**
 * 水仙纹瓣形排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；瓣数为零落 PETAL_ZERO，花径为零落 DIAMETER_ZERO；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；分度余角 = 360 % 瓣数；
 * 副冠径 = 花径 / 3（整数商）；瓣角 <24 度判过窄需减瓣，落 Degraded；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class NarcissusformHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        perPetalAngle = 0,
        angleRemainder = 0,
        coronaDiameter = 0,
        needReduce = false,
        advisedPetalCount = 0,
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
    var stats: NarcissusformStats = NarcissusformStats.Empty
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
            lastHint = "narcissusform-invalid-input"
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
            lastHint = "narcissusform-petal-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.PETAL_ZERO,
                messageKey = "narcissusform-petal-zero",
                adviceKey = "narcissusform-advice-set-petal",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = 0,
                angleRemainder = 0,
                coronaDiameter = 0,
                needReduce = true,
                advisedPetalCount = 0,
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
            lastHint = "narcissusform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "narcissusform-diameter-zero",
                adviceKey = "narcissusform-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                perPetalAngle = 0,
                angleRemainder = 0,
                coronaDiameter = 0,
                needReduce = false,
                advisedPetalCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val perPetalAngle = ANGLE_FULL / e.petalCount
        val angleRemainder = ANGLE_FULL % e.petalCount
        val coronaDiameter = e.flowerDiameter / CORONA_DENOMINATOR
        val needReduce = perPetalAngle < ANGLE_MIN
        val rawAdvised = if (needReduce) ANGLE_FULL / ANGLE_MIN else e.petalCount
        val advisedPetalCount = if (rawAdvised < ADVISED_FLOOR) ADVISED_FLOOR else rawAdvised
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = FormMark.TOO_CROWDED
            lastHint = "narcissusform-too-crowded"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_CROWDED,
                messageKey = "narcissusform-too-crowded",
                adviceKey = "narcissusform-advice-reduce-petal",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = perPetalAngle,
                angleRemainder = angleRemainder,
                coronaDiameter = coronaDiameter,
                needReduce = true,
                advisedPetalCount = advisedPetalCount,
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
            messageKey = "narcissusform-ready",
            adviceKey = "narcissusform-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            perPetalAngle = perPetalAngle,
            angleRemainder = angleRemainder,
            coronaDiameter = coronaDiameter,
            needReduce = false,
            advisedPetalCount = advisedPetalCount,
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
            angleRemainder = 0,
            coronaDiameter = 0,
            needReduce = false,
            advisedPetalCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 第 index 瓣（零起）的角向偏移；下标为负按零起算。 */
    fun angleAt(index: Int): Int = index.coerceAtLeast(0) * state.perPetalAngle

    companion object {
        /** 全周分度：一周 360 度。 */
        const val ANGLE_FULL = 360

        /** 瓣角下限：每瓣角小于 24 度即判过窄。 */
        const val ANGLE_MIN = 24

        /** 副冠径分母：副冠径取花径三分之一。 */
        const val CORONA_DENOMINATOR = 3

        /** 建议瓣数下限：花径再小也至少保留一瓣。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
