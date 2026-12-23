package io.legado.app.core.host.lilacblank

/**
 * 丁香纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：小花数、花序长、花序数 ≥0 合法，负值落 Failed；归因优先级为小花数为零 → 花序长为零 → 花序数为零；
 * 命中任一空态落 Empty 并回传对应文案键、建议键与空态序号；三参齐备落 Ready。
 * 本包不做除法，不涉除零；nowMs 仅入参透传，不取系统时钟。
 */
class LilacblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        racemeLength = 0,
        racemeCount = 0,
        stateIndex = 0,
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
    var stats: LilacblankStats = LilacblankStats.Empty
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
        if (e.flowerCount < 0 || e.racemeLength < 0 || e.racemeCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "lilacblank-invalid-input"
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
            lastHint = "lilacblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "lilacblank-flower-zero",
                adviceKey = "lilacblank-advice-supply-flower",
                resolved = false,
                flowerCount = 0,
                racemeLength = e.racemeLength,
                racemeCount = e.racemeCount,
                stateIndex = INDEX_FLOWER_ZERO,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.racemeLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                lengthInvalidCount = stats.lengthInvalidCount + 1,
            )
            lastMark = BlankMark.LENGTH_INVALID
            lastHint = "lilacblank-length-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.LENGTH_INVALID,
                messageKey = "lilacblank-length-invalid",
                adviceKey = "lilacblank-advice-set-length",
                resolved = false,
                flowerCount = e.flowerCount,
                racemeLength = 0,
                racemeCount = e.racemeCount,
                stateIndex = INDEX_LENGTH_INVALID,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.racemeCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                racemeZeroCount = stats.racemeZeroCount + 1,
            )
            lastMark = BlankMark.RACEME_ZERO
            lastHint = "lilacblank-raceme-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.RACEME_ZERO,
                messageKey = "lilacblank-raceme-zero",
                adviceKey = "lilacblank-advice-set-raceme",
                resolved = false,
                flowerCount = e.flowerCount,
                racemeLength = e.racemeLength,
                racemeCount = 0,
                stateIndex = INDEX_RACEME_ZERO,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "lilacblank-ready",
            adviceKey = "lilacblank-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            racemeLength = e.racemeLength,
            racemeCount = e.racemeCount,
            stateIndex = INDEX_READY,
        )
        configured = true
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            flowerCount = 0,
            racemeLength = 0,
            racemeCount = 0,
            stateIndex = 0,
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
        const val INDEX_READY = 0
        const val INDEX_FLOWER_ZERO = 1
        const val INDEX_LENGTH_INVALID = 2
        const val INDEX_RACEME_ZERO = 3
    }
}
