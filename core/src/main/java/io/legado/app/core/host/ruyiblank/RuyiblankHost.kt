package io.legado.app.core.host.ruyiblank

/**
 * 如意云头空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：云头数、头宽、边宽 ≥0 合法，负值零落 Failed；归因优先级为云头为零 → 头宽为零 → 边宽为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 */
class RuyiblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        headCount = 0,
        headWidth = 0,
        edgeWidth = 0,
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
    var stats: RuyiblankStats = RuyiblankStats.Empty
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
        if (e.headCount < 0 || e.headWidth < 0 || e.edgeWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "ruyiblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.headCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                headZeroCount = stats.headZeroCount + 1,
            )
            lastMark = BlankMark.HEAD_ZERO
            lastHint = "ruyiblank-head-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.HEAD_ZERO,
                messageKey = "ruyiblank-head-zero",
                adviceKey = "ruyiblank-advice-add-head",
                resolved = false,
                headCount = 0,
                headWidth = e.headWidth,
                edgeWidth = e.edgeWidth,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.headWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthInvalidCount = stats.widthInvalidCount + 1,
            )
            lastMark = BlankMark.WIDTH_INVALID
            lastHint = "ruyiblank-width-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.WIDTH_INVALID,
                messageKey = "ruyiblank-width-invalid",
                adviceKey = "ruyiblank-advice-set-width",
                resolved = false,
                headCount = e.headCount,
                headWidth = 0,
                edgeWidth = e.edgeWidth,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.edgeWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                edgeZeroCount = stats.edgeZeroCount + 1,
            )
            lastMark = BlankMark.EDGE_ZERO
            lastHint = "ruyiblank-edge-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.EDGE_ZERO,
                messageKey = "ruyiblank-edge-zero",
                adviceKey = "ruyiblank-advice-set-edge",
                resolved = false,
                headCount = e.headCount,
                headWidth = e.headWidth,
                edgeWidth = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "ruyiblank-ready",
            adviceKey = "ruyiblank-advice-none",
            resolved = true,
            headCount = e.headCount,
            headWidth = e.headWidth,
            edgeWidth = e.edgeWidth,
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
            headCount = 0,
            headWidth = 0,
            edgeWidth = 0,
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
