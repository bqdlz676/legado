package io.legado.app.core.host.chrysoblank

/**
 * 菊瓣纹空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：三项入参 ≥0 合法，负值落 Failed；瓣数为零归 PETAL_ZERO，花径为零归 DIAMETER_INVALID，
 * 圈数为零归 RING_ZERO，三类各落 Empty；三项均为正落 Ready。空态序号随文案键回传。
 * nowMs 仅入参透传，不取系统时钟。
 */
class ChrysoblankHost {

    /** 当前归因结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        blank = false,
        blankOrdinal = 0,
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
    var stats: ChrysoblankStats = ChrysoblankStats.Empty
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
        if (e.petalCount < 0 || e.flowerDiameter < 0 || e.ringCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "chrysoblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                petalZeroCount = stats.petalZeroCount + 1,
            )
            lastMark = BlankMark.PETAL_ZERO
            lastHint = "chrysoblank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO,
                messageKey = "chrysoblank-petal-zero",
                adviceKey = "chrysoblank-advice-set-count",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_PETAL_ZERO,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                ringCount = e.ringCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterInvalidCount = stats.diameterInvalidCount + 1,
            )
            lastMark = BlankMark.DIAMETER_INVALID
            lastHint = "chrysoblank-diameter-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_INVALID,
                messageKey = "chrysoblank-diameter-invalid",
                adviceKey = "chrysoblank-advice-set-diameter",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_DIAMETER_INVALID,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                ringCount = e.ringCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.ringCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                ringZeroCount = stats.ringZeroCount + 1,
            )
            lastMark = BlankMark.RING_ZERO
            lastHint = "chrysoblank-ring-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.RING_ZERO,
                messageKey = "chrysoblank-ring-zero",
                adviceKey = "chrysoblank-advice-set-ring",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_RING_ZERO,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                ringCount = e.ringCount,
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
            messageKey = "chrysoblank-ready",
            adviceKey = "chrysoblank-advice-none",
            resolved = true,
            blank = false,
            blankOrdinal = ORDINAL_NONE,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            ringCount = e.ringCount,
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
            blank = false,
            blankOrdinal = ORDINAL_NONE,
            petalCount = 0,
            flowerDiameter = 0,
            ringCount = 0,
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
        const val ORDINAL_NONE = 0
        const val ORDINAL_PETAL_ZERO = 1
        const val ORDINAL_DIAMETER_INVALID = 2
        const val ORDINAL_RING_ZERO = 3
    }
}
