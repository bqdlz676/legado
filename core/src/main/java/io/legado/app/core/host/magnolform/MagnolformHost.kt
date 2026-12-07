package io.legado.app.core.host.magnolform

/**
 * 玉兰纹花瓣配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；瓣数为零落 PETAL_ZERO，花径为零落 DIAMETER_ZERO；
 * 每瓣角 = 基准分度 / 瓣数（整数商，除法前先判瓣数为零）；瓣厚 = 花径 / 瓣数；
 * 瓣角 < 45 度判需减瓣落 Degraded，建议瓣数按 45 度反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class MagnolformHost {

    var state: FormResolution = defaultResolution()
        private set

    var stage: FormStage = FormStage.Empty
        private set

    var reasonCode: Int = 0
        private set

    var lastMark: FormMark = FormMark.READY
        private set

    var lastHint: String = ""
        private set

    var stats: MagnolformStats = MagnolformStats.Empty
        private set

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
            lastHint = "magnolform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, petalZeroCount = stats.petalZeroCount + 1)
            lastMark = FormMark.PETAL_ZERO
            lastHint = "magnolform-petal-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.PETAL_ZERO, messageKey = "magnolform-petal-zero",
                adviceKey = "magnolform-advice-set-petal", resolved = false,
                petalCount = 0, flowerDiameter = e.flowerDiameter, anglePerPetal = 0,
                petalThickness = 0, needReduce = true, baseSpan = BASE_SPAN,
                advisedCount = DEFAULT_PETAL_COUNT,
            )
            stage = FormStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, diameterZeroCount = stats.diameterZeroCount + 1)
            lastMark = FormMark.DIAMETER_ZERO
            lastHint = "magnolform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO, messageKey = "magnolform-diameter-zero",
                adviceKey = "magnolform-advice-set-diameter", resolved = false,
                petalCount = e.petalCount, flowerDiameter = 0, anglePerPetal = BASE_SPAN / e.petalCount,
                petalThickness = 0, needReduce = false, baseSpan = BASE_SPAN,
                advisedCount = e.petalCount,
            )
            stage = FormStage.Empty
            return state
        }
        val anglePerPetal = BASE_SPAN / e.petalCount
        val petalThickness = e.flowerDiameter / e.petalCount
        val needReduce = anglePerPetal < REDUCE_ANGLE
        val advisedCount = if (needReduce) MAX_PETAL else e.petalCount
        if (needReduce) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, reduceCount = stats.reduceCount + 1)
            lastMark = FormMark.NEED_REDUCE
            lastHint = "magnolform-need-reduce"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.NEED_REDUCE, messageKey = "magnolform-need-reduce",
                adviceKey = "magnolform-advice-reduce-petal", resolved = false,
                petalCount = e.petalCount, flowerDiameter = e.flowerDiameter, anglePerPetal = anglePerPetal,
                petalThickness = petalThickness, needReduce = true, baseSpan = BASE_SPAN,
                advisedCount = advisedCount,
            )
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY, messageKey = "magnolform-ready",
            adviceKey = "magnolform-advice-none", resolved = true,
            petalCount = e.petalCount, flowerDiameter = e.flowerDiameter, anglePerPetal = anglePerPetal,
            petalThickness = petalThickness, needReduce = false, baseSpan = BASE_SPAN,
            advisedCount = advisedCount,
        )
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = defaultResolution()
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    private fun defaultResolution(): FormResolution = FormResolution(
        reason = FormReason.READY, messageKey = "", adviceKey = "", resolved = false,
        petalCount = 0, flowerDiameter = 0, anglePerPetal = 0, petalThickness = 0,
        needReduce = false, baseSpan = BASE_SPAN, advisedCount = 0,
    )

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val BASE_SPAN = 360
        const val REDUCE_ANGLE = 45
        const val MAX_PETAL = BASE_SPAN / REDUCE_ANGLE
        const val DEFAULT_PETAL_COUNT = 6
    }
}
