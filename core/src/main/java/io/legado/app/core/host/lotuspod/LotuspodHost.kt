package io.legado.app.core.host.lotuspod

/**
 * 莲纹压印·瓣距排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径 ≥0 合法，负值落 Failed；花径为零落 Failed（瓣长无依托）；
 * 瓣数为零落 Empty；每瓣角 = 360 / 瓣数（整数度），夹角 >25 度判需双层落 Degraded；
 * 瓣长 = 花径 / 2（整数商）；单层最少瓣数 = 360 / 25 向上取整。除法前先判瓣数非零；
 * nowMs 仅入参透传，不读系统时钟。
 */
class LotuspodHost {

    /** 当前瓣距结论（不可变，外部只读）。 */
    var state: PodResolution = PodResolution(
        reason = PodReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        perPetalAngle = 0,
        angleRemainder = 0,
        petalLength = 0,
        needDouble = false,
        advisedCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: PodStage = PodStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PodMark = PodMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LotuspodStats = LotuspodStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: PodEvent): PodResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PodEvent.Inspect -> onInspect(event)
            PodEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: PodEvent.Inspect): PodResolution {
        if (e.petalCount < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PodMark.INVALID
            lastHint = "lotuspod-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = PodStage.Failed
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PodMark.INVALID
            lastHint = "lotuspod-diameter-zero"
            reasonCode = CODE_DIAMETER_ZERO
            stage = PodStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = PodMark.PETAL_ZERO
            lastHint = "lotuspod-petal-zero"
            reasonCode = 0
            state = PodResolution(
                reason = PodReason.PETAL_ZERO,
                messageKey = "lotuspod-petal-zero",
                adviceKey = "lotuspod-advice-add-petal",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = 0,
                angleRemainder = 0,
                petalLength = e.flowerDiameter / TWO,
                needDouble = false,
                advisedCount = advisedCount(),
            )
            configured = true
            stage = PodStage.Empty
            return state
        }
        val perPetalAngle = FULL_CIRCLE / e.petalCount
        val angleRemainder = FULL_CIRCLE % e.petalCount
        val petalLength = e.flowerDiameter / TWO
        val needDouble = perPetalAngle > DOUBLE_THRESHOLD
        if (needDouble) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                doubleNeededCount = stats.doubleNeededCount + 1,
            )
            lastMark = PodMark.DOUBLE_NEEDED
            lastHint = "lotuspod-double-needed"
            reasonCode = 0
            state = PodResolution(
                reason = PodReason.DOUBLE_NEEDED,
                messageKey = "lotuspod-double-needed",
                adviceKey = "lotuspod-advice-second-layer",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                perPetalAngle = perPetalAngle,
                angleRemainder = angleRemainder,
                petalLength = petalLength,
                needDouble = true,
                advisedCount = advisedCount(),
            )
            configured = true
            stage = PodStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = PodMark.READY
        lastHint = ""
        reasonCode = 0
        state = PodResolution(
            reason = PodReason.READY,
            messageKey = "lotuspod-ready",
            adviceKey = "lotuspod-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            perPetalAngle = perPetalAngle,
            angleRemainder = angleRemainder,
            petalLength = petalLength,
            needDouble = false,
            advisedCount = advisedCount(),
        )
        configured = true
        stage = PodStage.Ready
        return state
    }

    private fun onReset(): PodResolution {
        state = PodResolution(
            reason = PodReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            petalCount = 0,
            flowerDiameter = 0,
            perPetalAngle = 0,
            angleRemainder = 0,
            petalLength = 0,
            needDouble = false,
            advisedCount = 0,
        )
        configured = false
        stage = PodStage.Empty
        reasonCode = 0
        lastMark = PodMark.READY
        lastHint = ""
        return state
    }

    private fun advisedCount(): Int = (FULL_CIRCLE + DOUBLE_THRESHOLD - 1) / DOUBLE_THRESHOLD

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_DIAMETER_ZERO = 2
        const val FULL_CIRCLE = 360
        const val DOUBLE_THRESHOLD = 25
        const val TWO = 2
    }
}
