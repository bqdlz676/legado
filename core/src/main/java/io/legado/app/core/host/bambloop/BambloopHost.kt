package io.legado.app.core.host.bambloop

/**
 * 竹节纹排节状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：总高、节距 ≥0 合法，节距必须 >0，负值落 Failed；总高为零落 Empty；
 * 满节节数 = 总高 / 节距（整数商），末节余高 = 总高 % 节距；
 * 余高 >0 且不足半节（余高 < 节距 - 余高）判需截短，落 Degraded；其余落 Ready。
 * 除法前先判节距为零，杜绝除零；nowMs 仅入参透传，不取系统时钟。
 */
class BambloopHost {

    /** 当前排节结论（不可变，外部只读）。 */
    var state: LoopResolution = LoopResolution(
        reason = LoopReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        totalHeight = 0,
        pitch = 0,
        segmentCount = 0,
        remainder = 0,
        needTrim = false,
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
    var stats: BambloopStats = BambloopStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：排节检视与复位统一在此分派，外部不直接改内部结论，保证节数/余高/截短口径收口一处。 */
    fun dispatch(event: LoopEvent): LoopResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LoopEvent.Inspect -> onInspect(event)
            LoopEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: LoopEvent.Inspect): LoopResolution {
        if (e.totalHeight < 0 || e.pitch < 0 || e.pitch == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LoopMark.INVALID
            lastHint = "bambloop-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = LoopStage.Failed
            return state
        }
        if (e.totalHeight == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LoopMark.HEIGHT_ZERO
            lastHint = "bambloop-height-zero"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.HEIGHT_ZERO,
                messageKey = "bambloop-height-zero",
                adviceKey = "bambloop-advice-set-height",
                resolved = false,
                totalHeight = 0,
                pitch = e.pitch,
                segmentCount = 0,
                remainder = 0,
                needTrim = false,
            )
            configured = true
            stage = LoopStage.Empty
            return state
        }
        val segmentCount = e.totalHeight / e.pitch
        val remainder = e.totalHeight % e.pitch
        val needTrim = remainder > 0 && remainder < e.pitch - remainder
        if (needTrim) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                shortTailCount = stats.shortTailCount + 1,
            )
            lastMark = LoopMark.SHORT_TAIL
            lastHint = "bambloop-short-tail"
            reasonCode = 0
            state = LoopResolution(
                reason = LoopReason.SHORT_TAIL,
                messageKey = "bambloop-short-tail",
                adviceKey = "bambloop-advice-trim-tail",
                resolved = false,
                totalHeight = e.totalHeight,
                pitch = e.pitch,
                segmentCount = segmentCount,
                remainder = remainder,
                needTrim = true,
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
            messageKey = "bambloop-ready",
            adviceKey = "bambloop-advice-none",
            resolved = true,
            totalHeight = e.totalHeight,
            pitch = e.pitch,
            segmentCount = segmentCount,
            remainder = remainder,
            needTrim = false,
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
            totalHeight = 0,
            pitch = 0,
            segmentCount = 0,
            remainder = 0,
            needTrim = false,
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
    }
}
