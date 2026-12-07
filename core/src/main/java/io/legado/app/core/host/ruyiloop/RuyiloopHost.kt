package io.legado.app.core.host.ruyiloop

/**
 * 如意云头排头状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：云头数、边宽 ≥0 合法，负值落 Failed；云头数为零落 Empty；边宽为零落 Empty；
 * 占位宽 = 边宽 / 云头数（整数商，除法前先判云头数为零）；
 * 单头宽 = 占位宽 * 6 / 10；头间距 = 占位宽 - 单头宽；
 * 间距 < 4 判过窄，需减头重排，落 Degraded；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class RuyiloopHost {

    /** 当前排头结论（不可变，外部只读）。 */
    var state: LoopResolution = LoopResolution(
        reason = LoopReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        headCount = 0,
        edgeWidth = 0,
        slot = 0,
        headWidth = 0,
        gap = 0,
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
    var stats: RuyiloopStats = RuyiloopStats.Empty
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
        if (e.headCount < 0 || e.edgeWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LoopMark.INVALID
            lastHint = "ruyiloop-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = LoopStage.Failed
            return state
        }
        if (e.headCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LoopMark.COUNT_ZERO
            lastHint = "ruyiloop-count-zero"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.COUNT_ZERO,
                messageKey = "ruyiloop-count-zero",
                adviceKey = "ruyiloop-advice-add-head",
                resolved = false,
                headCount = 0,
                edgeWidth = e.edgeWidth,
                slot = 0,
                headWidth = 0,
                gap = 0,
                needReduce = false,
            )
            configured = true
            stage = LoopStage.Empty
            return state
        }
        if (e.edgeWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LoopMark.WIDTH_ZERO
            lastHint = "ruyiloop-width-zero"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.WIDTH_ZERO,
                messageKey = "ruyiloop-width-zero",
                adviceKey = "ruyiloop-advice-set-width",
                resolved = false,
                headCount = e.headCount,
                edgeWidth = 0,
                slot = 0,
                headWidth = 0,
                gap = 0,
                needReduce = false,
            )
            configured = true
            stage = LoopStage.Empty
            return state
        }
        val slot = e.edgeWidth / e.headCount
        val headWidth = slot * HEAD_RATIO_NUM / HEAD_RATIO_DEN
        val gap = slot - headWidth
        val needReduce = gap < GAP_MIN
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdCount = stats.crowdCount + 1,
            )
            lastMark = LoopMark.CROWDED
            lastHint = "ruyiloop-crowded"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.CROWDED,
                messageKey = "ruyiloop-crowded",
                adviceKey = "ruyiloop-advice-reduce-head",
                resolved = false,
                headCount = e.headCount,
                edgeWidth = e.edgeWidth,
                slot = slot,
                headWidth = headWidth,
                gap = gap,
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
            messageKey = "ruyiloop-ready",
            adviceKey = "ruyiloop-advice-none",
            resolved = true,
            headCount = e.headCount,
            edgeWidth = e.edgeWidth,
            slot = slot,
            headWidth = headWidth,
            gap = gap,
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
            headCount = 0,
            edgeWidth = 0,
            slot = 0,
            headWidth = 0,
            gap = 0,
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
        const val HEAD_RATIO_NUM = 6
        const val HEAD_RATIO_DEN = 10
        const val GAP_MIN = 4
    }
}
