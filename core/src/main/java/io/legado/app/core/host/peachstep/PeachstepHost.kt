package io.legado.app.core.host.peachstep

/**
 * 桃纹压印排布间距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：桃数、本宽 ≥0 合法，负值落 Failed；桃数为零落 Empty；
 * 每桃间距 = 本宽 / 桃数（整数商，除法前先判桃数为零）；末桃余宽 = 本宽 - 间距 * 桃数；
 * 间距 <6 判过密落 Degraded；nowMs 仅入参透传，不取系统时钟。
 */
class PeachstepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        peachCount = 0,
        boardWidth = 0,
        spacing = 0,
        trailing = 0,
        crowded = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PeachstepStats = PeachstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.peachCount < 0 || e.boardWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "peachstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.peachCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = StepMark.COUNT_ZERO
            lastHint = "peachstep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO,
                messageKey = "peachstep-count-zero",
                adviceKey = "peachstep-advice-set-count",
                resolved = false,
                peachCount = 0,
                boardWidth = e.boardWidth,
                spacing = 0,
                trailing = 0,
                crowded = true,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.boardWidth / e.peachCount
        val trailing = e.boardWidth - spacing * e.peachCount
        val crowded = spacing < CROWD_BOUND
        if (crowded) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdedCount = stats.crowdedCount + 1,
            )
            lastMark = StepMark.CROWDED
            lastHint = "peachstep-crowded"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CROWDED,
                messageKey = "peachstep-crowded",
                adviceKey = "peachstep-advice-reduce-peaches",
                resolved = false,
                peachCount = e.peachCount,
                boardWidth = e.boardWidth,
                spacing = spacing,
                trailing = trailing,
                crowded = true,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "peachstep-ready",
            adviceKey = "peachstep-advice-none",
            resolved = true,
            peachCount = e.peachCount,
            boardWidth = e.boardWidth,
            spacing = spacing,
            trailing = trailing,
            crowded = false,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            peachCount = 0,
            boardWidth = 0,
            spacing = 0,
            trailing = 0,
            crowded = false,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CROWD_BOUND = 6
    }
}
