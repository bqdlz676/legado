package io.legado.app.core.host.batblank

/**
 * 蝠纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：翼展、折数、间距 ≥0 合法，负值落 Failed；归因优先级为翼展为零 → 折数为零 → 间距为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 * nowMs 仅入参透传；包间互不 import。
 */
class BatblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        wingspan = 0,
        foldCount = 0,
        pitch = 0,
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
    var stats: BatblankStats = BatblankStats.Empty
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
        if (e.wingspan < 0 || e.foldCount < 0 || e.pitch < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "batblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.wingspan == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                spanZeroCount = stats.spanZeroCount + 1,
            )
            lastMark = BlankMark.SPAN_ZERO
            lastHint = "batblank-span-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.SPAN_ZERO,
                messageKey = "batblank-span-zero",
                adviceKey = "batblank-advice-set-span",
                resolved = false,
                wingspan = 0,
                foldCount = e.foldCount,
                pitch = e.pitch,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.foldCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                foldInvalidCount = stats.foldInvalidCount + 1,
            )
            lastMark = BlankMark.FOLD_INVALID
            lastHint = "batblank-fold-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FOLD_INVALID,
                messageKey = "batblank-fold-invalid",
                adviceKey = "batblank-advice-set-folds",
                resolved = false,
                wingspan = e.wingspan,
                foldCount = 0,
                pitch = e.pitch,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.pitch == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                pitchZeroCount = stats.pitchZeroCount + 1,
            )
            lastMark = BlankMark.PITCH_ZERO
            lastHint = "batblank-pitch-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PITCH_ZERO,
                messageKey = "batblank-pitch-zero",
                adviceKey = "batblank-advice-set-pitch",
                resolved = false,
                wingspan = e.wingspan,
                foldCount = e.foldCount,
                pitch = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "batblank-ready",
            adviceKey = "batblank-advice-none",
            resolved = true,
            wingspan = e.wingspan,
            foldCount = e.foldCount,
            pitch = e.pitch,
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
            wingspan = 0,
            foldCount = 0,
            pitch = 0,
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
