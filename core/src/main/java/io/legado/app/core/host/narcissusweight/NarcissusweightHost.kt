package io.legado.app.core.host.narcissusweight

/**
 * 水仙纹压深配重状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；纸厚为零落 THICKNESS_ZERO；
 * 安全临界深度 = 纸厚 × 3 / 5（整数商，除法前先判纸厚为零）；压深严格大于临界深度判压穿，落 Degraded；
 * 背面凸高 = 压深 × 2 / 3（整数商）；压穿时建议压深取临界深度，下限一像素；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class NarcissusweightHost {

    /** 当前配重结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        pressDepth = 0,
        paperThickness = 0,
        reliefHeight = 0,
        pierced = false,
        thresholdDepth = 0,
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
    var stats: NarcissusweightStats = NarcissusweightStats.Empty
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
            lastHint = "narcissusweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                thicknessZeroCount = stats.thicknessZeroCount + 1,
            )
            lastMark = WeightMark.THICKNESS_ZERO
            lastHint = "narcissusweight-thickness-zero"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.THICKNESS_ZERO,
                messageKey = "narcissusweight-thickness-zero",
                adviceKey = "narcissusweight-advice-set-thickness",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = 0,
                reliefHeight = 0,
                pierced = false,
                thresholdDepth = 0,
                suggestedDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val thresholdDepth = e.paperThickness * SAFE_NUMERATOR / SAFE_DENOMINATOR
        val pierced = e.pressDepth > thresholdDepth
        val reliefHeight = e.pressDepth * CONVEX_NUMERATOR / CONVEX_DENOMINATOR
        val suggestedRaw = if (pierced) thresholdDepth else e.pressDepth
        val suggestedDepth = if (pierced) {
            if (suggestedRaw < SUGGEST_FLOOR) SUGGEST_FLOOR else suggestedRaw
        } else {
            suggestedRaw
        }
        if (pierced) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                pierceCount = stats.pierceCount + 1,
            )
            lastMark = WeightMark.PIERCED
            lastHint = "narcissusweight-pierced"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.PIERCED,
                messageKey = "narcissusweight-pierced",
                adviceKey = "narcissusweight-advice-shallow",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = e.paperThickness,
                reliefHeight = reliefHeight,
                pierced = true,
                thresholdDepth = thresholdDepth,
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
            messageKey = "narcissusweight-ready",
            adviceKey = "narcissusweight-advice-none",
            resolved = true,
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            reliefHeight = reliefHeight,
            pierced = false,
            thresholdDepth = thresholdDepth,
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
            thresholdDepth = 0,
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
        /** 安全临界分子：纸厚 × 3。 */
        const val SAFE_NUMERATOR = 3

        /** 安全临界分母：纸厚 / 5。 */
        const val SAFE_DENOMINATOR = 5

        /** 凸高分子：压深 × 2。 */
        const val CONVEX_NUMERATOR = 2

        /** 凸高分母：压深 / 3。 */
        const val CONVEX_DENOMINATOR = 3

        /** 建议压深下限：临界深度过薄时也至少保留一像素压痕。 */
        const val SUGGEST_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
