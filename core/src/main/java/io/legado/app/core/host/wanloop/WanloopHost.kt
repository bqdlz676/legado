package io.legado.app.core.host.wanloop

/**
 * 万字不到头纹单元落笔状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：边长、线宽 ≥0 合法，线宽不得超过边长，负值或超宽落 Failed；边长为零落 Empty；
 * 净空 = side - 2*stroke，笔画总长 = 4*side - 2*stroke（四段中心线段整型累加）；
 * 净空 <2 判需减笔，落 Degraded；其余落 Ready。本包不做除法，不涉除零；nowMs 仅入参透传。
 */
class WanloopHost {

    /** 当前落笔结论（不可变，外部只读）。 */
    var state: LoopResolution = LoopResolution(
        reason = LoopReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        side = 0,
        stroke = 0,
        strokeTotal = 0,
        clearance = 0,
        needReduce = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: LoopStage = LoopStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LoopMark = LoopMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WanloopStats = WanloopStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: LoopEvent): LoopResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LoopEvent.Inspect -> onInspect(event)
            LoopEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: LoopEvent.Inspect): LoopResolution {
        if (e.side < 0 || e.stroke < 0 || e.stroke > e.side) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LoopMark.INVALID
            lastHint = "wanloop-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = LoopStage.Failed
            return state
        }
        if (e.side == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LoopMark.SIDE_ZERO
            lastHint = "wanloop-side-zero"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.SIDE_ZERO,
                messageKey = "wanloop-side-zero",
                adviceKey = "wanloop-advice-set-side",
                resolved = false,
                side = 0,
                stroke = e.stroke,
                strokeTotal = 0,
                clearance = 0,
                needReduce = false,
            )
            configured = true
            stage = LoopStage.Empty
            return state
        }
        val clearance = e.side - 2 * e.stroke
        val strokeTotal = 4 * e.side - 2 * e.stroke
        val needReduce = clearance < CLEARANCE_BOUND
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = LoopMark.CLEARANCE_LOW
            lastHint = "wanloop-clearance-low"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.CLEARANCE_LOW,
                messageKey = "wanloop-clearance-low",
                adviceKey = "wanloop-advice-reduce-stroke",
                resolved = false,
                side = e.side,
                stroke = e.stroke,
                strokeTotal = strokeTotal,
                clearance = clearance,
                needReduce = true,
            )
            configured = true
            stage = LoopStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = LoopMark.READY
        lastHint = ""
        reasonCode = 0
        state = LoopResolution(
            reason = LoopReason.READY,
            messageKey = "wanloop-ready",
            adviceKey = "wanloop-advice-none",
            resolved = true,
            side = e.side,
            stroke = e.stroke,
            strokeTotal = strokeTotal,
            clearance = clearance,
            needReduce = false,
        )
        configured = true
        stage = LoopStage.Ready
        return state
    }

    private fun onReset(): LoopResolution {
        state = LoopResolution(
            reason = LoopReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            side = 0,
            stroke = 0,
            strokeTotal = 0,
            clearance = 0,
            needReduce = false,
        )
        configured = false
        stage = LoopStage.Empty
        reasonCode = 0
        lastMark = LoopMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CLEARANCE_BOUND = 2
    }
}
