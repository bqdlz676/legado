package io.legado.app.core.host.apricotblank

/**
 * 杏花纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径、花数 ≥0 才合法；瓣数为负或花数为负落 Failed（INVALID）；花径为负落 Failed（DIAMETER_ILLEGAL）；
 * 瓣数为零落 Empty（PETAL_ZERO）；花径为零落 Empty（DIAMETER_ILLEGAL）；花数为零落 Empty（COUNT_ZERO）；
 * 归因优先级：非法负值 → 瓣数为零 → 花径为零 → 花数为零 → Ready；本包不做除法，不涉除零；
 * nowMs 仅入参透传，不取系统时钟。
 */
class ApricotblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        flowerCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ApricotblankStats = ApricotblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.petalCount < 0 || e.flowerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "apricotblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerDiameter < 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                diameterIllegalCount = stats.diameterIllegalCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ILLEGAL
            lastHint = "apricotblank-diameter-illegal"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "apricotblank-diameter-illegal",
                adviceKey = "apricotblank-advice-check-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                petalZeroCount = stats.petalZeroCount + 1,
            )
            lastMark = BlankMark.PETAL_ZERO
            lastHint = "apricotblank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO,
                messageKey = "apricotblank-petal-zero",
                adviceKey = "apricotblank-advice-set-petals",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterIllegalCount = stats.diameterIllegalCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ILLEGAL
            lastHint = "apricotblank-diameter-illegal"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "apricotblank-diameter-illegal",
                adviceKey = "apricotblank-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = BlankMark.COUNT_ZERO
            lastHint = "apricotblank-count-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.COUNT_ZERO,
                messageKey = "apricotblank-count-zero",
                adviceKey = "apricotblank-advice-set-count",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                flowerCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "apricotblank-ready",
            adviceKey = "apricotblank-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            flowerCount = e.flowerCount,
        )
        configured = true
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            petalCount = 0,
            flowerDiameter = 0,
            flowerCount = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
