package io.legado.app.core.host.daylilyform

/**
 * 萱草纹花位排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、茎长 ≥0 合法，负值落 Failed；花数为零落 FLOWER_ZERO，茎长为零落 STEM_ZERO；
 * 每花间距 = 茎长 / 花数（整数商，除法前先判花数为零）；末花余长 = 茎长 % 花数；
 * 间距 <6 判过密需减花，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class DaylilyformHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        stemLength = 0,
        spacing = 0,
        remainderTail = 0,
        needReduce = false,
        advisedCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DaylilyformStats = DaylilyformStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 每来一条事件先累计 eventTotal 再分派，统计计数与判定路径解耦，复位后累计读数仍可追溯全部过往事件。
     */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.flowerCount < 0 || e.stemLength < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "daylilyform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = FormMark.FLOWER_ZERO
            lastHint = "daylilyform-flower-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.FLOWER_ZERO,
                messageKey = "daylilyform-flower-zero",
                adviceKey = "daylilyform-advice-set-count",
                resolved = false,
                flowerCount = 0,
                stemLength = e.stemLength,
                spacing = 0,
                remainderTail = 0,
                needReduce = true,
                advisedCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.stemLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                stemZeroCount = stats.stemZeroCount + 1,
            )
            lastMark = FormMark.STEM_ZERO
            lastHint = "daylilyform-stem-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.STEM_ZERO,
                messageKey = "daylilyform-stem-zero",
                adviceKey = "daylilyform-advice-set-stem",
                resolved = false,
                flowerCount = e.flowerCount,
                stemLength = 0,
                spacing = 0,
                remainderTail = 0,
                needReduce = false,
                advisedCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val spacing = e.stemLength / e.flowerCount
        val remainderTail = e.stemLength % e.flowerCount
        val needReduce = spacing < SPACING_MIN
        val rawAdvised = if (needReduce) e.stemLength / SPACING_MIN else e.flowerCount
        val advisedCount = if (rawAdvised < ADVISED_FLOOR) ADVISED_FLOOR else rawAdvised
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = FormMark.TOO_DENSE
            lastHint = "daylilyform-too-dense"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_DENSE,
                messageKey = "daylilyform-too-dense",
                adviceKey = "daylilyform-advice-reduce-count",
                resolved = false,
                flowerCount = e.flowerCount,
                stemLength = e.stemLength,
                spacing = spacing,
                remainderTail = remainderTail,
                needReduce = true,
                advisedCount = advisedCount,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "daylilyform-ready",
            adviceKey = "daylilyform-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            stemLength = e.stemLength,
            spacing = spacing,
            remainderTail = remainderTail,
            needReduce = false,
            advisedCount = advisedCount,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            flowerCount = 0,
            stemLength = 0,
            spacing = 0,
            remainderTail = 0,
            needReduce = false,
            advisedCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 第 index 花（零起）的基线偏移；下标为负按零起算。 */
    fun spacingAt(index: Int): Int = index.coerceAtLeast(0) * state.spacing

    companion object {
        /** 间距下限：相邻两花间距小于 6 即判过密。 */
        const val SPACING_MIN = 6

        /** 建议花数下限：茎长再短也至少保留一花。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
