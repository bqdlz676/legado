package io.legado.app.core.host.peachblank

/**
 * 桃纹压印空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：果宽、果高、桃数 ≥0 才合法；果宽为负或桃数为负落 Failed（INVALID）；
 * 果高为负落 Failed（HEIGHT_ILLEGAL）；果宽为零落 Empty（WIDTH_ZERO）；桃数为零落 Empty（COUNT_ZERO）；
 * 归因优先级：非法负值 → 果宽为零 → 桃数为零 → Ready；本包不做除法，不涉除零；
 * nowMs 仅入参透传，不取系统时钟。
 */
class PeachblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fruitWidth = 0,
        fruitHeight = 0,
        peachCount = 0,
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
    var stats: PeachblankStats = PeachblankStats.Empty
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
        if (e.fruitWidth < 0 || e.peachCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "peachblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.fruitHeight < 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                heightIllegalCount = stats.heightIllegalCount + 1,
            )
            lastMark = BlankMark.HEIGHT_ILLEGAL
            lastHint = "peachblank-height-illegal"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.HEIGHT_ILLEGAL,
                messageKey = "peachblank-height-illegal",
                adviceKey = "peachblank-advice-check-height",
                resolved = false,
                fruitWidth = e.fruitWidth,
                fruitHeight = e.fruitHeight,
                peachCount = e.peachCount,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.fruitWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            lastMark = BlankMark.WIDTH_ZERO
            lastHint = "peachblank-width-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.WIDTH_ZERO,
                messageKey = "peachblank-width-zero",
                adviceKey = "peachblank-advice-set-width",
                resolved = false,
                fruitWidth = 0,
                fruitHeight = e.fruitHeight,
                peachCount = e.peachCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.peachCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = BlankMark.COUNT_ZERO
            lastHint = "peachblank-count-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.COUNT_ZERO,
                messageKey = "peachblank-count-zero",
                adviceKey = "peachblank-advice-set-count",
                resolved = false,
                fruitWidth = e.fruitWidth,
                fruitHeight = e.fruitHeight,
                peachCount = 0,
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
            messageKey = "peachblank-ready",
            adviceKey = "peachblank-advice-none",
            resolved = true,
            fruitWidth = e.fruitWidth,
            fruitHeight = e.fruitHeight,
            peachCount = e.peachCount,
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
            fruitWidth = 0,
            fruitHeight = 0,
            peachCount = 0,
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
