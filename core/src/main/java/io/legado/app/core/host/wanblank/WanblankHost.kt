package io.legado.app.core.host.wanblank

/**
 * 万字不到头纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：单元数、边长不得为负，负值落 Failed；归因优先级为单元为零 → 线宽非法 → 边长为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready。本包不做除法，不涉除零。
 */
class WanblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        cells = 0,
        stroke = 0,
        side = 0,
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
    var stats: WanblankStats = WanblankStats.Empty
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
        if (e.cells < 0 || e.side < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "wanblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.cells == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                cellZeroCount = stats.cellZeroCount + 1,
            )
            lastMark = BlankMark.CELL_ZERO
            lastHint = "wanblank-cell-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.CELL_ZERO,
                messageKey = "wanblank-cell-zero",
                adviceKey = "wanblank-advice-add-cells",
                resolved = false,
                cells = 0,
                stroke = e.stroke,
                side = e.side,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.stroke <= 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                strokeInvalidCount = stats.strokeInvalidCount + 1,
            )
            lastMark = BlankMark.STROKE_INVALID
            lastHint = "wanblank-stroke-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.STROKE_INVALID,
                messageKey = "wanblank-stroke-invalid",
                adviceKey = "wanblank-advice-set-stroke",
                resolved = false,
                cells = e.cells,
                stroke = e.stroke,
                side = e.side,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.side == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                sideZeroCount = stats.sideZeroCount + 1,
            )
            lastMark = BlankMark.SIDE_ZERO
            lastHint = "wanblank-side-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.SIDE_ZERO,
                messageKey = "wanblank-side-zero",
                adviceKey = "wanblank-advice-set-side",
                resolved = false,
                cells = e.cells,
                stroke = e.stroke,
                side = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "wanblank-ready",
            adviceKey = "wanblank-advice-none",
            resolved = true,
            cells = e.cells,
            stroke = e.stroke,
            side = e.side,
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
            cells = 0,
            stroke = 0,
            side = 0,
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
