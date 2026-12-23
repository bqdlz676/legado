package io.legado.app.core.host.chrysoweight

/**
 * 菊瓣压深配重状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；纸厚为零落 THICKNESS_ZERO；
 * 建议压深 = 纸厚 × 3 / 5（整数商，除法前先判纸厚为零）；压深 > 建议压深判压穿，落 Degraded；
 * 凸高 = 纸厚 − 压深，压深超纸厚时兜底为 0；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class ChrysoweightHost {

    /** 当前配重结论（不可变，外部只读）。 */
    var state: PressResolution = PressResolution(
        reason = PressReason.READY,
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
    var stage: PressStage = PressStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PressMark = PressMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChrysoweightStats = ChrysoweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: PressEvent): PressResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PressEvent.Inspect -> onInspect(event)
            PressEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: PressEvent.Inspect): PressResolution {
        if (e.pressDepth < 0 || e.paperThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PressMark.INVALID
            lastHint = "chrysoweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = PressStage.Failed
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = PressMark.THICKNESS_ZERO
            lastHint = "chrysoweight-thickness-zero"
            reasonCode = 0
            state = PressResolution(
                reason = PressReason.THICKNESS_ZERO,
                messageKey = "chrysoweight-thickness-zero",
                adviceKey = "chrysoweight-advice-set-thickness",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = 0,
                reliefHeight = 0,
                pierced = false,
                suggestedDepth = 0,
            )
            configured = true
            stage = PressStage.Empty
            return state
        }
        val suggestedDepth = e.paperThickness * SAFE_NUMERATOR / SAFE_DENOMINATOR
        val pierced = e.pressDepth > suggestedDepth
        val rawRelief = e.paperThickness - e.pressDepth
        val reliefHeight = if (rawRelief < 0) 0 else rawRelief
        if (pierced) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                pierceCount = stats.pierceCount + 1,
            )
            lastMark = PressMark.PIERCED
            lastHint = "chrysoweight-pierced"
            reasonCode = 0
            state = PressResolution(
                reason = PressReason.PIERCED,
                messageKey = "chrysoweight-pierced",
                adviceKey = "chrysoweight-advice-shallow",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = e.paperThickness,
                reliefHeight = reliefHeight,
                pierced = true,
                suggestedDepth = suggestedDepth,
            )
            configured = true
            stage = PressStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = PressMark.READY
        lastHint = ""
        reasonCode = 0
        state = PressResolution(
            reason = PressReason.READY,
            messageKey = "chrysoweight-ready",
            adviceKey = "chrysoweight-advice-none",
            resolved = true,
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            reliefHeight = reliefHeight,
            pierced = false,
            suggestedDepth = suggestedDepth,
        )
        configured = true
        stage = PressStage.Ready
        return state
    }

    private fun onReset(): PressResolution {
        state = PressResolution(
            reason = PressReason.READY,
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
        stage = PressStage.Empty
        reasonCode = 0
        lastMark = PressMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val SAFE_NUMERATOR = 3
        const val SAFE_DENOMINATOR = 5
    }
}
