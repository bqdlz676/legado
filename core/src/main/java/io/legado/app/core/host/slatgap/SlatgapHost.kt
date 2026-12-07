package io.legado.app.core.host.slatgap

/**
 * 简缝张力迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 张力收缝：closedBy = 张力 × 原始缝宽 / 1000，实际缝宽 = 原始缝宽 - closedBy；
 * - 卷曲判据：原始缝宽 > 简宽 / 5（整数除法，简宽非正已在入口拦下）；
 * - 建议张力：卷曲时把缝收回到简宽五分之一所需张力，按比例折算并钳到 0..1000；
 * - 张力越界先钳制再计算；缝宽为零落 Empty；负时刻 / 负缝宽 / 简宽非正落 Failed。
 */
class SlatgapHost {

    /** 当前简缝面孔（不可变，外部只读）。 */
    var state: SlatgapFace = emptyFace(0L)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SlatgapStage = SlatgapStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlatgapMark = SlatgapMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SlatgapStats = SlatgapStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: SlatgapEvent): SlatgapFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SlatgapEvent.Measure -> onMeasure(event.gap, event.width, event.tension, event.nowMs)
            SlatgapEvent.Reset -> onReset()
        }
    }

    /** 一次缝宽测量，算出实际缝宽、卷曲判定与建议张力。 */
    fun measure(gap: Int, width: Int, tension: Int, nowMs: Long): SlatgapFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "nowMs is negative", nowMs)
        }
        if (width <= 0) {
            return markInvalid("width-non-positive", "width is non-positive", nowMs)
        }
        if (gap < 0) {
            return markInvalid("gap-negative", "gap is negative", nowMs)
        }
        if (gap == 0) {
            state = emptyFace(nowMs)
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastMark = SlatgapMark.EMPTY
            lastHint = "gap-zero"
            stage = SlatgapStage.Empty
            reason = ""
            return state
        }

        var degraded = false
        var effectiveTension = tension
        if (tension < TENSION_MIN || tension > TENSION_MAX) {
            effectiveTension = tension.coerceIn(TENSION_MIN, TENSION_MAX)
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        val fifth = width / 5
        val curled = gap > fifth
        val closedBy = effectiveTension * gap / 1000
        val actualGap = gap - closedBy
        val suggestedTension = suggestedTension(gap, fifth, curled)

        if (curled) {
            degraded = true
            stats = stats.copy(curledCount = stats.curledCount + 1)
        }

        state = SlatgapFace(
            gap = gap,
            width = width,
            tension = effectiveTension,
            actualGap = actualGap,
            curled = curled,
            suggestedTension = suggestedTension,
            nowMs = nowMs,
        )
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = when {
            curled -> SlatgapMark.CURLED
            degraded -> SlatgapMark.CLAMPED
            else -> SlatgapMark.READY
        }
        lastHint = if (degraded) "degraded" else ""
        stage = if (degraded) SlatgapStage.Degraded else SlatgapStage.Ready
        reason = ""
        return state
    }

    /** 建议张力：卷曲时把超出五分之一的缝收掉；分母缝宽已在入口判正。 */
    private fun suggestedTension(gap: Int, fifth: Int, curled: Boolean): Int {
        if (!curled || gap <= 0) {
            return 0
        }
        val pull = gap - fifth
        val raw = pull * 1000 / gap
        return raw.coerceIn(TENSION_MIN, TENSION_MAX)
    }

    private fun onMeasure(gap: Int, width: Int, tension: Int, nowMs: Long): SlatgapFace =
        measure(gap, width, tension, nowMs)

    private fun markInvalid(hint: String, cause: String, nowMs: Long): SlatgapFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SlatgapMark.INVALID
        lastHint = hint
        stage = SlatgapStage.Failed
        reason = cause
        state = emptyFace(nowMs)
        return state
    }

    private fun onReset(): SlatgapFace {
        state = emptyFace(0L)
        stage = SlatgapStage.Empty
        reason = ""
        lastMark = SlatgapMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(nowMs: Long): SlatgapFace = SlatgapFace(
        gap = 0,
        width = 0,
        tension = 0,
        actualGap = 0,
        curled = false,
        suggestedTension = 0,
        nowMs = nowMs,
    )
}
