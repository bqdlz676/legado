package io.legado.app.core.host.mallowform

/**
 * 葵纹瓣形配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，瓣数必须 >0，负值落 Failed；花径为零落 Empty；
 * 每瓣角 = 360 / 瓣数（整数商，除法前先判瓣数为零）；外瓣长 = 花径 / 2；
 * 每瓣角 <20 度判需减瓣，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class MallowformHost {

    /** 当前瓣形结论（不可变，外部只读）。 */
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
    var stats: MallowformStats = MallowformStats.Empty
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
        if (e.petalCount < 0 || e.flowerDiameter < 0 || e.petalCount == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "mallowform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.NO_SIZE
            lastHint = "mallowform-no-size"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.NO_SIZE,
                messageKey = "mallowform-no-size",
                adviceKey = "mallowform-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                perPetalAngle = FULL_CIRCLE / e.petalCount,
                petalLength = 0,
                needReduce = false,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val perPetalAngle = FULL_CIRCLE / e.petalCount
        val petalLength = e.flowerDiameter / 2
        val needReduce = perPetalAngle < ANGLE_MIN
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = FormMark.TOO_MANY
            lastHint = "mallowform-too-many"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_MANY,
                messageKey = "mallowform-too-many",
                adviceKey = "mallowform-advice-reduce-petals",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = perPetalAngle,
                petalLength = petalLength,
                needReduce = true,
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
            messageKey = "mallowform-ready",
            adviceKey = "mallowform-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            perPetalAngle = perPetalAngle,
            petalLength = petalLength,
            needReduce = false,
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
        const val ANGLE_MIN = 20
        const val FULL_CIRCLE = 360
    }
}
