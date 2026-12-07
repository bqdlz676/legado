package io.legado.app.core.host.pearweight

/**
 * 梨花纹压印压深计量状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；纸厚为零落 Empty；
 * 压穿判据：压深 *5 > 纸厚 *3（交叉相乘，避免除零与浮点）；凸高 = 纸厚 - 压深，托底为 0；
 * 压穿落 Degraded；建议压深 = 纸厚 *3 /5，安全态维持现状；nowMs 仅入参透传，不取系统时钟。
 */
class PearweightHost {

    /** 当前压深结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        pressDepth = 0,
        paperThickness = 0,
        reliefHeight = 0,
        pierced = false,
        suggestedDepth = 0,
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
    var stats: PearweightStats = PearweightStats.Empty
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
        if (e.pressDepth < 0 || e.paperThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "pearweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                thickZeroCount = stats.thickZeroCount + 1,
            )
            lastMark = WeightMark.THICK_ZERO
            lastHint = "pearweight-thick-zero"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.THICK_ZERO,
                messageKey = "pearweight-thick-zero",
                adviceKey = "pearweight-advice-check-thickness",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = 0,
                reliefHeight = 0,
                pierced = true,
                suggestedDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val pierced = e.pressDepth.toLong() * PIERCE_NUM > e.paperThickness.toLong() * PIERCE_DEN
        val rawRelief = e.paperThickness - e.pressDepth
        val reliefHeight = if (rawRelief > 0) rawRelief else 0
        val suggestedDepth = if (pierced) {
            e.paperThickness * PIERCE_DEN / PIERCE_NUM
        } else {
            e.pressDepth
        }
        if (pierced) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                piercedCount = stats.piercedCount + 1,
            )
            lastMark = WeightMark.PIERCED
            lastHint = "pearweight-pierced"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.PIERCED,
                messageKey = "pearweight-pierced",
                adviceKey = "pearweight-advice-shallow-press",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = e.paperThickness,
                reliefHeight = reliefHeight,
                pierced = true,
                suggestedDepth = suggestedDepth,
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
            messageKey = "pearweight-ready",
            adviceKey = "pearweight-advice-none",
            resolved = true,
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            reliefHeight = reliefHeight,
            pierced = false,
            suggestedDepth = suggestedDepth,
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
            pierced = false,
            suggestedDepth = 0,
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
        const val PIERCE_NUM = 5
        const val PIERCE_DEN = 3
    }
}
