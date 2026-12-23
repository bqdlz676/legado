package io.legado.app.core.host.narcissusblank

/**
 * 水仙纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：三项入参 ≥0 合法，负值落 Failed；归因优先级为瓣数为零 → 花径非法 → 花数为零；
 * 三类空态各落对应 Empty 并给补充建议；三项均为正落 Ready。空态序号随文案键回传。
 * nowMs 仅入参透传，不取系统时钟。
 */
class NarcissusblankHost {

    /** 当前归因结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        blank = false,
        blankOrdinal = ORDINAL_NONE,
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
    var stats: NarcissusblankStats = NarcissusblankStats.Empty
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
        if (e.petalCount < 0 || e.flowerDiameter < 0 || e.flowerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "narcissusblank-invalid-input"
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
            lastHint = "narcissusblank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO,
                messageKey = "narcissusblank-petal-zero",
                adviceKey = "narcissusblank-advice-add-petal",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_PETAL_ZERO,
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
            lastHint = "narcissusblank-diameter-illegal"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "narcissusblank-diameter-illegal",
                adviceKey = "narcissusblank-advice-fix-diameter",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_DIAMETER_ILLEGAL,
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
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "narcissusblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "narcissusblank-flower-zero",
                adviceKey = "narcissusblank-advice-add-flower",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_FLOWER_ZERO,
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
            messageKey = "narcissusblank-ready",
            adviceKey = "narcissusblank-advice-none",
            resolved = true,
            blank = false,
            blankOrdinal = ORDINAL_NONE,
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
            blank = false,
            blankOrdinal = ORDINAL_NONE,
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
        const val ORDINAL_NONE = 0
        const val ORDINAL_PETAL_ZERO = 1
        const val ORDINAL_DIAMETER_ILLEGAL = 2
        const val ORDINAL_FLOWER_ZERO = 3
    }
}
