package io.legado.app.core.host.knotweedweight

/**
 * 蓼穗纹压深配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，纸厚必须 >0，负值落 Failed；压深为零落 Empty；
 * 压穿判定：压深 * 5 > 纸厚 * 3（即压深 > 纸厚 3/5，等于边界不判穿）；
 * 凸高 = 纸厚 - 压深，压深及纸厚后记 0；建议压深 = 纸厚 * 3 / 5（整数商）。
 * 除法前先判纸厚为零；乘法走 Long 中间量防整型溢出；nowMs 仅入参透传。
 */
class KnotweedweightHost {

    /** 当前压深结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        pressDepth = 0,
        paperThickness = 0,
        reliefHeight = 0,
        pierce = false,
        advisedDepth = 0,
        capturedAt = 0L,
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
    var stats: KnotweedweightStats = KnotweedweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Inspect -> onInspect(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: WeightEvent.Inspect): WeightResolution {
        if (e.pressDepth < 0 || e.paperThickness < 0 || e.paperThickness == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "knotweedweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        val advisedDepth = e.paperThickness.toLong() * THREE / FIVE
        if (e.pressDepth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.NO_PRESS
            lastHint = "knotweedweight-no-press"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.NO_PRESS,
                messageKey = "knotweedweight-no-press",
                adviceKey = "knotweedweight-advice-set-depth",
                resolved = false,
                pressDepth = 0,
                paperThickness = e.paperThickness,
                reliefHeight = e.paperThickness,
                pierce = false,
                advisedDepth = advisedDepth.toInt(),
                capturedAt = e.nowMs,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val pierce = e.pressDepth.toLong() * FIVE > e.paperThickness.toLong() * THREE
        val reliefHeight = if (e.pressDepth >= e.paperThickness) 0 else e.paperThickness - e.pressDepth
        if (pierce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                pierceCount = stats.pierceCount + 1,
            )
            lastMark = WeightMark.PIERCE
            lastHint = "knotweedweight-pierce"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.PIERCE,
                messageKey = "knotweedweight-pierce",
                adviceKey = "knotweedweight-advice-lift-depth",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = e.paperThickness,
                reliefHeight = reliefHeight,
                pierce = true,
                advisedDepth = advisedDepth.toInt(),
                capturedAt = e.nowMs,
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
            messageKey = "knotweedweight-ready",
            adviceKey = "knotweedweight-advice-none",
            resolved = true,
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            reliefHeight = reliefHeight,
            pierce = false,
            advisedDepth = advisedDepth.toInt(),
            capturedAt = e.nowMs,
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
            reliefHeight = 0,
            pierce = false,
            advisedDepth = 0,
            capturedAt = 0L,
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
