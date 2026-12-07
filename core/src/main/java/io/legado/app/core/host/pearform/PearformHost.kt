package io.legado.app.core.host.pearform

/**
 * 梨花纹压印瓣形配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；瓣数为零/花径为零落 Empty；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；瓣长 = 花径 / 2；
 * 每瓣角 <36 度判需减瓣落 Degraded；建议瓣数取满 36 度的上限 10，正常态维持现状；
 * nowMs 仅入参透传，不取系统时钟。
 */
class PearformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        anglePerPetal = 0,
        petalLength = 0,
        needTrim = false,
        suggestedCount = 0,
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
    var stats: PearformStats = PearformStats.Empty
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
            lastHint = "pearform-invalid-input"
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
            lastHint = "pearform-petal-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.PETAL_ZERO,
                messageKey = "pearform-petal-zero",
                adviceKey = "pearform-advice-set-petals",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                anglePerPetal = 0,
                petalLength = 0,
                needTrim = true,
                suggestedCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diamZeroCount = stats.diamZeroCount + 1,
            )
            lastMark = FormMark.DIAM_ZERO
            lastHint = "pearform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAM_ZERO,
                messageKey = "pearform-diameter-zero",
                adviceKey = "pearform-advice-check-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                anglePerPetal = FULL_CIRCLE / e.petalCount,
                petalLength = 0,
                needTrim = false,
                suggestedCount = e.petalCount,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val anglePerPetal = FULL_CIRCLE / e.petalCount
        val petalLength = e.flowerDiameter / 2
        val needTrim = anglePerPetal < ANGLE_BOUND
        val suggestedCount = if (needTrim) TRIM_COUNT else e.petalCount
        if (needTrim) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                trimCount = stats.trimCount + 1,
            )
            lastMark = FormMark.TRIM
            lastHint = "pearform-trim"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TRIM,
                messageKey = "pearform-trim",
                adviceKey = "pearform-advice-reduce-petals",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                anglePerPetal = anglePerPetal,
                petalLength = petalLength,
                needTrim = true,
                suggestedCount = suggestedCount,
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
            messageKey = "pearform-ready",
            adviceKey = "pearform-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            anglePerPetal = anglePerPetal,
            petalLength = petalLength,
            needTrim = false,
            suggestedCount = suggestedCount,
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
            anglePerPetal = 0,
            petalLength = 0,
            needTrim = false,
            suggestedCount = 0,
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
        const val FULL_CIRCLE = 360
        const val ANGLE_BOUND = 36
        const val TRIM_COUNT = 10
    }
}
