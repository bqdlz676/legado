package io.legado.app.core.host.daylilyblank

/**
 * 萱草纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：三项入参 ≥0 合法，负值落 Failed；归因优先级为花数为零 → 茎长非法 → 茎段为零；
 * 三类空态各落对应 Empty 并给补充建议；三项均为正落 Ready。空态序号随文案键回传。
 * nowMs 仅入参透传，不取系统时钟。
 */
class DaylilyblankHost {

    /** 当前归因结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        blank = false,
        blankOrdinal = ORDINAL_NONE,
        flowerCount = 0,
        stemLength = 0,
        segmentCount = 0,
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
    var stats: DaylilyblankStats = DaylilyblankStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 每来一条事件先累计 eventTotal 再分派，统计计数与判定路径解耦，复位后累计读数仍可追溯全部过往事件。
     */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.flowerCount < 0 || e.stemLength < 0 || e.segmentCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "daylilyblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "daylilyblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "daylilyblank-flower-zero",
                adviceKey = "daylilyblank-advice-add-flower",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_FLOWER_ZERO,
                flowerCount = 0,
                stemLength = e.stemLength,
                segmentCount = e.segmentCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.stemLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                stemIllegalCount = stats.stemIllegalCount + 1,
            )
            lastMark = BlankMark.STEM_ILLEGAL
            lastHint = "daylilyblank-stem-illegal"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.STEM_ILLEGAL,
                messageKey = "daylilyblank-stem-illegal",
                adviceKey = "daylilyblank-advice-fix-stem",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_STEM_ILLEGAL,
                flowerCount = e.flowerCount,
                stemLength = 0,
                segmentCount = e.segmentCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.segmentCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                segmentZeroCount = stats.segmentZeroCount + 1,
            )
            lastMark = BlankMark.SEGMENT_ZERO
            lastHint = "daylilyblank-segment-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.SEGMENT_ZERO,
                messageKey = "daylilyblank-segment-zero",
                adviceKey = "daylilyblank-advice-add-segment",
                resolved = false,
                blank = true,
                blankOrdinal = ORDINAL_SEGMENT_ZERO,
                flowerCount = e.flowerCount,
                stemLength = e.stemLength,
                segmentCount = 0,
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
            messageKey = "daylilyblank-ready",
            adviceKey = "daylilyblank-advice-none",
            resolved = true,
            blank = false,
            blankOrdinal = ORDINAL_NONE,
            flowerCount = e.flowerCount,
            stemLength = e.stemLength,
            segmentCount = e.segmentCount,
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
            flowerCount = 0,
            stemLength = 0,
            segmentCount = 0,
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
        const val ORDINAL_FLOWER_ZERO = 1
        const val ORDINAL_STEM_ILLEGAL = 2
        const val ORDINAL_SEGMENT_ZERO = 3
    }
}
