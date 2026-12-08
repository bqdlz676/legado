package io.legado.app.core.host.fishweight

/**
 * 鱼纹压印·压深配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，纸厚必须 >0，负值或纸厚为零落 Failed；压深为零落 Empty；
 * 压穿判定：压深 * 5 > 纸厚 * 3（即压深 > 纸厚 3/5，等于边界不判穿），落 Degraded；
 * 凸高 = min(压深, 纸厚)；余厚 = max(纸厚 - 压深, 0)；建议压深 = 纸厚 * 3 / 5（整数商）。
 * 除法前先判纸厚为零；乘法走 Long 中间量防整型溢出；nowMs 仅入参透传。
 */
class FishweightHost {

    /** 当前压深结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        pressDepth = 0,
        paperThickness = 0,
        raisedHeight = 0,
        remainingThickness = 0,
        pierced = false,
        advisedDepth = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FishweightStats = FishweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Press 配比或 Reset 复位；
     *  计数与分流在同一处收口，避免漏计事件或把复位误当成一次按压结论。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Press -> onPress(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onPress(e: WeightEvent.Press): WeightResolution {
        if (e.pressDepth < 0 || e.paperThickness < 0 || e.paperThickness == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "fishweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        val advisedDepth = e.paperThickness * THREE / FIVE
        if (e.pressDepth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.NO_PRESS
            lastHint = "fishweight-no-press"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.NO_PRESS,
                messageKey = "fishweight-no-press",
                adviceKey = "fishweight-advice-set-depth",
                resolved = false,
                pressDepth = 0,
                paperThickness = e.paperThickness,
                raisedHeight = e.paperThickness,
                remainingThickness = e.paperThickness,
                pierced = false,
                advisedDepth = advisedDepth,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val pierced = e.pressDepth.toLong() * FIVE > e.paperThickness.toLong() * THREE
        val raisedHeight = if (e.pressDepth >= e.paperThickness) e.paperThickness else e.pressDepth
        val remainingThickness = if (e.pressDepth >= e.paperThickness) 0 else e.paperThickness - e.pressDepth
        if (pierced) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                pierceCount = stats.pierceCount + 1,
            )
            lastMark = WeightMark.PIERCE
            lastHint = "fishweight-pierce"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.PIERCE,
                messageKey = "fishweight-pierce",
                adviceKey = "fishweight-advice-lift-depth",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = e.paperThickness,
                raisedHeight = raisedHeight,
                remainingThickness = remainingThickness,
                pierced = true,
                advisedDepth = advisedDepth,
            )
            configured = true
            stage = WeightStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "fishweight-ready",
            adviceKey = "fishweight-advice-none",
            resolved = true,
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            raisedHeight = raisedHeight,
            remainingThickness = remainingThickness,
            pierced = false,
            advisedDepth = advisedDepth,
        )
        configured = true
        stage = WeightStage.Ready
        return state
    }

    private fun onReset(): WeightResolution {
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            pressDepth = 0,
            paperThickness = 0,
            raisedHeight = 0,
            remainingThickness = 0,
            pierced = false,
            advisedDepth = 0,
        )
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val THREE = 3
        const val FIVE = 5
    }
}
