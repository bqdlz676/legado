package io.legado.app.core.host.pageruler

/** 行标尺状态机（纯 JVM 整数算术，可单测）：按字高/行距/段间距排基线，余量不足给 Degraded。 */
class PagerulerHost {

    var state: RulerState = RulerState(false, emptyList(), 0, 0, 0)
        private set
    var stage: RulerStage = RulerStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: RulerMark = RulerMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: RulerStats = RulerStats.Empty
        private set

    private var configured: Boolean = false
    private var hasDegraded: Boolean = false

    /** 事件入口：先累计事件总数再分发；失败态保留已有基线不回滚，越界规格直接落 Failed 不进排算。 */
    fun dispatch(event: RulerEvent): RulerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RulerEvent.Measure -> onMeasure(event.spec, event.nowMs)
            is RulerEvent.Fail -> onFail(event.reason)
            RulerEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(spec: RulerSpec, nowMs: Long): RulerState {
        val invalid = spec.charHeight < 1 ||
            spec.lineGap < 0 ||
            spec.paraGap < 0 ||
            spec.topPadding < 0 ||
            spec.bottomPadding < 0 ||
            spec.viewportHeight < 1
        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = RulerMark.INVALID
            lastHint = "invalid-spec"
            reason = "ruler-spec-out-of-range"
            stage = RulerStage.Failed
            return state
        }
        val step = spec.charHeight + spec.lineGap
        val available = spec.viewportHeight - spec.topPadding - spec.bottomPadding
        if (available < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = RulerMark.INVALID
            lastHint = "padding-exceeds-viewport"
            reason = "padding-exceeds-viewport"
            stage = RulerStage.Failed
            return state
        }
        val lines = available / step
        val leftover = available - lines * step
        val baselines = ArrayList<Int>(lines)
        for (i in 0 until lines) {
            baselines.add(spec.topPadding + spec.charHeight + i * step)
        }
        val reasons = ArrayList<String>(3)
        if (lines == 0) reasons.add("no-full-line-fits")
        if (lines > 0 && leftover < spec.charHeight / 2) reasons.add("tail-margin-below-half-char")
        if (spec.paraGap > step) reasons.add("para-gap-exceeds-line-step")
        val degraded = reasons.isNotEmpty()
        state = RulerState(true, baselines.toList(), lines, leftover, step)
        configured = true
        hasDegraded = degraded
        stats = stats.copy(
            linesMeasured = stats.linesMeasured + lines,
            leftoverPxTotal = stats.leftoverPxTotal + leftover,
        )
        if (degraded) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = RulerMark.DEGRADED
            lastHint = reasons.joinToString(";")
            stage = RulerStage.Degraded
        } else {
            lastMark = RulerMark.PLAIN
            lastHint = ""
            stage = RulerStage.Ready
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): RulerState {
        stage = RulerStage.Failed
        this.reason = reason
        lastMark = RulerMark.FAILED
        lastHint = "ruler-failed"
        return state
    }

    private fun onReset(): RulerState {
        state = RulerState(false, emptyList(), 0, 0, 0)
        configured = false
        hasDegraded = false
        reason = ""
        lastMark = RulerMark.PLAIN
        lastHint = ""
        stage = RulerStage.Empty
        return state
    }
}
