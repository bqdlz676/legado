package io.legado.app.core.host.wanjoin

/**
 * 万字不到头纹转角接续状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：邻角、当前角须在 0–359 整数度，边长 ≥0；越界或负值落 Failed；边长为零落 Empty；
 * 邻角差 = abs(angle - prevAngle)，差 ≤2 判顺接，差 >2 判错缝落 Degraded；
 * 建议角：错缝时回邻角对齐，否则归正到最近 90° 折角（360 归 0）。nowMs 仅入参透传。
 */
class WanjoinHost {

    /** 当前接续结论（不可变，外部只读）。 */
    var state: JoinResolution = JoinResolution(
        reason = JoinReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        prevAngle = 0,
        angle = 0,
        side = 0,
        diff = 0,
        joined = false,
        staggered = false,
        suggestedAngle = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: JoinStage = JoinStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: JoinMark = JoinMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WanjoinStats = WanjoinStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: JoinEvent): JoinResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is JoinEvent.Inspect -> onInspect(event)
            JoinEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: JoinEvent.Inspect): JoinResolution {
        val angleOutOfRange = e.prevAngle < 0 || e.prevAngle > 359 || e.angle < 0 || e.angle > 359
        if (angleOutOfRange || e.side < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = JoinMark.INVALID
            lastHint = "wanjoin-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = JoinStage.Failed
            return state
        }
        if (e.side == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = JoinMark.SIDE_ZERO
            lastHint = "wanjoin-side-zero"
            reasonCode = 0
            state = JoinResolution(
                reason = JoinReason.SIDE_ZERO,
                messageKey = "wanjoin-side-zero",
                adviceKey = "wanjoin-advice-set-side",
                resolved = false,
                prevAngle = e.prevAngle,
                angle = e.angle,
                side = 0,
                diff = 0,
                joined = false,
                staggered = false,
                suggestedAngle = e.prevAngle,
            )
            configured = true
            stage = JoinStage.Empty
            return state
        }
        val diff = absDiff(e.angle, e.prevAngle)
        val staggered = diff > JOIN_TOLERANCE
        val snapped = snapCardinal(e.angle)
        val suggestedAngle = if (staggered) e.prevAngle else snapped
        val joined = !staggered
        if (staggered) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                staggerCount = stats.staggerCount + 1,
            )
            lastMark = JoinMark.STAGGERED
            lastHint = "wanjoin-staggered"
            reasonCode = 0
            state = JoinResolution(
                reason = JoinReason.STAGGERED,
                messageKey = "wanjoin-staggered",
                adviceKey = "wanjoin-advice-align-neighbor",
                resolved = false,
                prevAngle = e.prevAngle,
                angle = e.angle,
                side = e.side,
                diff = diff,
                joined = false,
                staggered = true,
                suggestedAngle = suggestedAngle,
            )
            configured = true
            stage = JoinStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = JoinMark.READY
        lastHint = ""
        reasonCode = 0
        state = JoinResolution(
            reason = JoinReason.READY,
            messageKey = "wanjoin-ready",
            adviceKey = "wanjoin-advice-none",
            resolved = true,
            prevAngle = e.prevAngle,
            angle = e.angle,
            side = e.side,
            diff = diff,
            joined = joined,
            staggered = false,
            suggestedAngle = suggestedAngle,
        )
        configured = true
        stage = JoinStage.Ready
        return state
    }

    private fun onReset(): JoinResolution {
        state = JoinResolution(
            reason = JoinReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            prevAngle = 0,
            angle = 0,
            side = 0,
            diff = 0,
            joined = false,
            staggered = false,
            suggestedAngle = 0,
        )
        configured = false
        stage = JoinStage.Empty
        reasonCode = 0
        lastMark = JoinMark.READY
        lastHint = ""
        return state
    }

    private fun absDiff(a: Int, b: Int): Int {
        val raw = a - b
        return if (raw < 0) -raw else raw
    }

    private fun snapCardinal(angle: Int): Int {
        val snapped = ((angle + CARDINAL_HALF) / CARDINAL) * CARDINAL
        return if (snapped == FULL_CIRCLE) 0 else snapped
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val JOIN_TOLERANCE = 2
        const val CARDINAL = 90
        const val CARDINAL_HALF = 45
        const val FULL_CIRCLE = 360
    }
}
