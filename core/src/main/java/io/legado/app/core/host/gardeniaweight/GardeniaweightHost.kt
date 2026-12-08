package io.legado.app.core.host.gardeniaweight

/**
 * 栀子纹压深状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；纸厚为零落 Empty；
 * 凸高余量 = 纸厚 - 压深；安全压深 = 纸厚 ×3/5；压深 > 安全压深判压穿落 Degraded，
 * 等于边界不穿；建议压深 = 安全压深；nowMs 仅入参透传，不取系统时钟。
 */
class GardeniaweightHost {

    /** 当前压深结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        pressDepth = 0,
        paperThickness = 0,
        reliefHeight = 0,
        through = false,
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
    var stats: GardeniaweightStats = GardeniaweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；压深结论在此收口，避免旁路直接改状态。 */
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
            lastHint = "gardeniaweight-invalid-input"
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
            lastHint = "gardeniaweight-thickness-zero"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.THICKNESS_ZERO,
                messageKey = "gardeniaweight-thickness-zero",
                adviceKey = "gardeniaweight-advice-set-thickness",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = 0,
                reliefHeight = 0,
                through = false,
                suggestedDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val safeDepth = e.paperThickness * SAFE_FRACTION_NUMERATOR / SAFE_FRACTION_DENOMINATOR
        val reliefHeight = e.paperThickness - e.pressDepth
        val through = e.pressDepth > safeDepth
        if (through) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                throughCount = stats.throughCount + 1,
            )
            lastMark = WeightMark.THROUGH
            lastHint = "gardeniaweight-through"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.THROUGH,
                messageKey = "gardeniaweight-through",
                adviceKey = "gardeniaweight-advice-shallow-depth",
                resolved = false,
                pressDepth = e.pressDepth,
                paperThickness = e.paperThickness,
                reliefHeight = reliefHeight,
                through = true,
                suggestedDepth = safeDepth,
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
            messageKey = "gardeniaweight-ready",
            adviceKey = "gardeniaweight-advice-none",
            resolved = true,
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            reliefHeight = reliefHeight,
            through = false,
            suggestedDepth = safeDepth,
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
            through = false,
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
        const val SAFE_FRACTION_NUMERATOR = 3
        const val SAFE_FRACTION_DENOMINATOR = 5
    }
}
