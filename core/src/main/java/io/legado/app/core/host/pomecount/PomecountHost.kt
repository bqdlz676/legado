package io.legado.app.core.host.pomecount

/**
 * 石榴纹果数排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：果数、本宽 ≥0 合法，负值落 Failed；任一为零落 Empty；
 * 间距 = 本宽 / 果数，余宽 = 本宽 % 果数（除法与取模前先判果数为零）；
 * 减果判定：间距 < 6。nowMs 仅入参透传，不读系统时钟。
 */
class PomecountHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: CountResolution = CountResolution(
        reason = CountReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fruitCount = 0,
        width = 0,
        spacing = 0,
        leftover = 0,
        needReduce = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CountStage = CountStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CountMark = CountMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PomecountStats = PomecountStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: CountEvent): CountResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CountEvent.Inspect -> onInspect(event)
            CountEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: CountEvent.Inspect): CountResolution {
        if (e.fruitCount < 0 || e.width < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CountMark.INVALID
            lastHint = "pomecount-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = CountStage.Failed
            return state
        }
        if (e.fruitCount == 0 || e.width == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CountMark.EMPTY_ZERO
            lastHint = "pomecount-empty-zero"
            reasonCode = 0
            state = CountResolution(
                reason = CountReason.EMPTY_ZERO,
                messageKey = "pomecount-empty-zero",
                adviceKey = "pomecount-advice-set-count",
                resolved = false,
                fruitCount = e.fruitCount,
                width = e.width,
                spacing = 0,
                leftover = 0,
                needReduce = false,
            )
            configured = true
            stage = CountStage.Empty
            return state
        }
        val spacing = e.width / e.fruitCount
        val leftover = e.width % e.fruitCount
        val needReduce = spacing < MIN_SPACING
        if (needReduce) {
            stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
            lastMark = CountMark.CROWDED
            lastHint = "pomecount-crowded"
            reasonCode = 0
            state = CountResolution(
                reason = CountReason.CROWDED,
                messageKey = "pomecount-crowded",
                adviceKey = "pomecount-advice-reduce-fruit",
                resolved = false,
                fruitCount = e.fruitCount,
                width = e.width,
                spacing = spacing,
                leftover = leftover,
                needReduce = true,
            )
            configured = true
            stage = CountStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = CountMark.READY
        lastHint = ""
        reasonCode = 0
        state = CountResolution(
            reason = CountReason.READY,
            messageKey = "pomecount-ready",
            adviceKey = "pomecount-advice-none",
            resolved = true,
            fruitCount = e.fruitCount,
            width = e.width,
            spacing = spacing,
            leftover = leftover,
            needReduce = false,
        )
        configured = true
        stage = CountStage.Ready
        return state
    }

    private fun onReset(): CountResolution {
        state = CountResolution(
            reason = CountReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            fruitCount = 0,
            width = 0,
            spacing = 0,
            leftover = 0,
            needReduce = false,
        )
        configured = false
        stage = CountStage.Empty
        reasonCode = 0
        lastMark = CountMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val MIN_SPACING = 6
    }
}
