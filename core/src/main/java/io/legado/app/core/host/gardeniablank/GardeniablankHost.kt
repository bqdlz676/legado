package io.legado.app.core.host.gardeniablank

/**
 * 栀子纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径、圈数 ≥0 才合法；瓣数为负或圈数为负落 Failed（INVALID）；
 * 花径为负落 Failed（DIAMETER_ILLEGAL）；瓣数为零落 Empty（COUNT_ZERO）；
 * 圈数为零落 Empty（RING_ZERO）；归因优先级：非法负值 → 花径非法 → 瓣数为零 → 圈数为零 → Ready；
 * 本包不做除法，不涉除零；nowMs 仅入参透传，不取系统时钟。
 */
class GardeniablankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        ringCount = 0,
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
    var stats: GardeniablankStats = GardeniablankStats.Empty
        private set

    /** 事件入口：评估事件计入事件总数；Reset 为幂等复位，不计入事件总数。归因结论在此收口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        return when (event) {
            is BlankEvent.Inspect -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onInspect(event)
            }
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.petalCount < 0 || e.ringCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "gardeniablank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.INVALID,
                messageKey = "gardeniablank-invalid-input",
                adviceKey = "",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                ringCount = e.ringCount,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerDiameter < 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                diameterIllegalCount = stats.diameterIllegalCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ILLEGAL
            lastHint = "gardeniablank-diameter-illegal"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "gardeniablank-diameter-illegal",
                adviceKey = "gardeniablank-advice-check-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                ringCount = e.ringCount,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = BlankMark.COUNT_ZERO
            lastHint = "gardeniablank-count-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.COUNT_ZERO,
                messageKey = "gardeniablank-count-zero",
                adviceKey = "gardeniablank-advice-set-count",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                ringCount = e.ringCount,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.ringCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                ringZeroCount = stats.ringZeroCount + 1,
            )
            lastMark = BlankMark.RING_ZERO
            lastHint = "gardeniablank-ring-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.RING_ZERO,
                messageKey = "gardeniablank-ring-zero",
                adviceKey = "gardeniablank-advice-set-rings",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                ringCount = 0,
            )
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "gardeniablank-ready",
            adviceKey = "gardeniablank-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            ringCount = e.ringCount,
        )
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
            ringCount = 0,
        )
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
