package io.legado.app.core.host.fishscale

/**
 * 鱼纹压印·鱼数排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：鱼数、本宽 ≥0 合法，本宽必须 >0，负值或本宽为零落 Failed；鱼数为零落 Empty；
 * 槽位 = 本宽 / 鱼数（整数商）；鱼宽 = 槽位 * 3 / 4；间距 = 槽位 - 鱼宽；
 * 间距 <4 判过密落 Degraded；建议鱼数 = 本宽 / 单槽最少宽度。除法前先判零；nowMs 仅入参透传。
 */
class FishscaleHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: ScaleResolution = ScaleResolution(
        reason = ScaleReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fishCount = 0,
        boardWidth = 0,
        slot = 0,
        fishWidth = 0,
        spacing = 0,
        needReduce = false,
        advisedCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: ScaleStage = ScaleStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScaleMark = ScaleMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FishscaleStats = FishscaleStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Layout 排布或 Reset 复位；
     *  计数与分流在同一处收口，避免漏计事件或把复位误当成一次排布结论。 */
    fun dispatch(event: ScaleEvent): ScaleResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ScaleEvent.Layout -> onLayout(event)
            ScaleEvent.Reset -> onReset()
        }
    }

    private fun onLayout(e: ScaleEvent.Layout): ScaleResolution {
        if (e.fishCount < 0 || e.boardWidth < 0 || e.boardWidth == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ScaleMark.INVALID
            lastHint = "fishscale-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = ScaleStage.Failed
            return state
        }
        val advisedCount = e.boardWidth / SLOT_MIN
        if (e.fishCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = ScaleMark.NO_FISH
            lastHint = "fishscale-no-fish"
            reasonCode = 0
            state = ScaleResolution(
                reason = ScaleReason.NO_FISH,
                messageKey = "fishscale-no-fish",
                adviceKey = "fishscale-advice-add-fish",
                resolved = false,
                fishCount = 0,
                boardWidth = e.boardWidth,
                slot = 0,
                fishWidth = 0,
                spacing = 0,
                needReduce = false,
                advisedCount = advisedCount,
            )
            configured = true
            stage = ScaleStage.Empty
            return state
        }
        val slot = e.boardWidth / e.fishCount
        val fishWidth = slot * THREE / FOUR
        val spacing = slot - fishWidth
        val needReduce = spacing < MIN_GAP
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdCount = stats.crowdCount + 1,
            )
            lastMark = ScaleMark.CROWDED
            lastHint = "fishscale-crowded"
            reasonCode = 0
            state = ScaleResolution(
                reason = ScaleReason.CROWDED,
                messageKey = "fishscale-crowded",
                adviceKey = "fishscale-advice-reduce-fish",
                resolved = false,
                fishCount = e.fishCount,
                boardWidth = e.boardWidth,
                slot = slot,
                fishWidth = fishWidth,
                spacing = spacing,
                needReduce = true,
                advisedCount = advisedCount,
            )
            configured = true
            stage = ScaleStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = ScaleMark.READY
        lastHint = ""
        reasonCode = 0
        state = ScaleResolution(
            reason = ScaleReason.READY,
            messageKey = "fishscale-ready",
            adviceKey = "fishscale-advice-none",
            resolved = true,
            fishCount = e.fishCount,
            boardWidth = e.boardWidth,
            slot = slot,
            fishWidth = fishWidth,
            spacing = spacing,
            needReduce = false,
            advisedCount = advisedCount,
        )
        configured = true
        stage = ScaleStage.Ready
        return state
    }

    private fun onReset(): ScaleResolution {
        state = ScaleResolution(
            reason = ScaleReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            fishCount = 0,
            boardWidth = 0,
            slot = 0,
            fishWidth = 0,
            spacing = 0,
            needReduce = false,
            advisedCount = 0,
        )
        configured = false
        stage = ScaleStage.Empty
        reasonCode = 0
        lastMark = ScaleMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val THREE = 3
        const val FOUR = 4
        const val MIN_GAP = 4
        const val SLOT_MIN = 14
    }
}
