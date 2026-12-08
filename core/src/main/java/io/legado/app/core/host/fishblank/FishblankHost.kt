package io.legado.app.core.host.fishblank

/**
 * 鱼纹压印·空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：鱼数、身长、本宽均不得为负，负值落 Failed；鱼数为零落 Empty（无鱼）；
 * 身长为零落 Empty（身长非法）；本宽为零落 Empty（无本宽）；身长 > 本宽落 Degraded；
 * 三入口齐备落 Ready。空态序号随文案键一同回传，供壳层直接取对应提示；nowMs 仅入参透传。
 */
class FishblankHost {

    /** 当前空态结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fishCount = 0,
        bodyLength = 0,
        boardWidth = 0,
        emptyKind = 0,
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
    var stats: FishblankStats = FishblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Check 判定或 Reset 复位；
     *  计数与分流在同一处收口，避免漏计事件或把复位误当成一次落纹结论。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Check -> onCheck(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onCheck(e: BlankEvent.Check): BlankResolution {
        if (e.fishCount < 0 || e.bodyLength < 0 || e.boardWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "fishblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.fishCount == 0) {
            return emitEmpty(
                reason = BlankReason.NO_FISH,
                mark = BlankMark.NO_FISH,
                hint = "fishblank-no-fish",
                advice = "fishblank-advice-add-fish",
                fishCount = e.fishCount,
                bodyLength = e.bodyLength,
                boardWidth = e.boardWidth,
                emptyKind = KIND_NO_FISH,
            )
        }
        if (e.bodyLength == 0) {
            return emitEmpty(
                reason = BlankReason.BODY_ILLEGAL,
                mark = BlankMark.BODY_ILLEGAL,
                hint = "fishblank-body-illegal",
                advice = "fishblank-advice-set-body",
                fishCount = e.fishCount,
                bodyLength = e.bodyLength,
                boardWidth = e.boardWidth,
                emptyKind = KIND_BODY_ILLEGAL,
            )
        }
        if (e.boardWidth == 0) {
            return emitEmpty(
                reason = BlankReason.NO_BOARD,
                mark = BlankMark.NO_BOARD,
                hint = "fishblank-no-board",
                advice = "fishblank-advice-set-board",
                fishCount = e.fishCount,
                bodyLength = e.bodyLength,
                boardWidth = e.boardWidth,
                emptyKind = KIND_NO_BOARD,
            )
        }
        if (e.bodyLength > e.boardWidth) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                overflowCount = stats.overflowCount + 1,
            )
            lastMark = BlankMark.BODY_OVERFLOW
            lastHint = "fishblank-body-overflow"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.BODY_OVERFLOW,
                messageKey = "fishblank-body-overflow",
                adviceKey = "fishblank-advice-shorten-body",
                resolved = false,
                fishCount = e.fishCount,
                bodyLength = e.bodyLength,
                boardWidth = e.boardWidth,
                emptyKind = 0,
            )
            configured = true
            stage = BlankStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "fishblank-ready",
            adviceKey = "fishblank-advice-none",
            resolved = true,
            fishCount = e.fishCount,
            bodyLength = e.bodyLength,
            boardWidth = e.boardWidth,
            emptyKind = 0,
        )
        configured = true
        stage = BlankStage.Ready
        return state
    }

    private fun emitEmpty(
        reason: BlankReason,
        mark: BlankMark,
        hint: String,
        advice: String,
        fishCount: Int,
        bodyLength: Int,
        boardWidth: Int,
        emptyKind: Int,
    ): BlankResolution {
        stats = stats.copy(
            emptyCount = stats.emptyCount + 1,
            blankKindCount = stats.blankKindCount + 1,
        )
        lastMark = mark
        lastHint = hint
        reasonCode = 0
        state = BlankResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            fishCount = fishCount,
            bodyLength = bodyLength,
            boardWidth = boardWidth,
            emptyKind = emptyKind,
        )
        configured = true
        stage = BlankStage.Empty
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            fishCount = 0,
            bodyLength = 0,
            boardWidth = 0,
            emptyKind = 0,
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
        const val KIND_NO_FISH = 1
        const val KIND_BODY_ILLEGAL = 2
        const val KIND_NO_BOARD = 3
    }
}
