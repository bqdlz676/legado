package io.legado.app.core.host.pageturn

/** 翻页进度状态机（纯 JVM 整数算术，可单测）：页码钳位到合法区间，折算百分比与剩余页数。 */
class PageturnHost {

    var state: TurnState = TurnState(false, 0, 0, 0, false)
        private set
    var stage: TurnStage = TurnStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: TurnMark = TurnMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: TurnStats = TurnStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：先累计事件总数再分发；失败态保留已有进度不回滚，越界页码就近夹到合法区间。 */
    fun dispatch(event: TurnEvent): TurnState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TurnEvent.Progress -> onProgress(event.current, event.total, event.chapterOffset, event.chapterTotal)
            is TurnEvent.Fail -> onFail(event.reason)
            TurnEvent.Reset -> onReset()
        }
    }

    private fun onProgress(current: Int, total: Int, chapterOffset: Int, chapterTotal: Int): TurnState {
        if (total < 0 || chapterTotal < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = TurnMark.INVALID
            lastHint = "negative-bound"
            reason = "page-bound-negative"
            stage = TurnStage.Failed
            return state
        }
        if (total == 0) {
            state = TurnState(false, 0, 0, 0, false)
            configured = false
            lastMark = TurnMark.EMPTY
            lastHint = "total-zero"
            stage = TurnStage.Empty
            reason = ""
            return state
        }
        var clamped = false
        var cur = current
        if (cur < 0) { cur = 0; clamped = true }
        if (cur > total) { cur = total; clamped = true }
        var off = chapterOffset
        if (off < 0) { off = 0; clamped = true }
        if (off > chapterTotal) { off = chapterTotal; clamped = true }
        val percent = cur * 100 / total
        val remaining = total - cur
        val chapterPercent = if (chapterTotal > 0) off * 100 / chapterTotal else 0
        state = TurnState(true, percent, remaining, chapterPercent, clamped)
        configured = true
        stats = stats.copy(
            progressSnap = percent,
            remainingSnap = remaining,
        )
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = TurnMark.CLAMPED
            lastHint = "out-of-range-clamped"
            stage = TurnStage.Degraded
        } else {
            lastMark = TurnMark.PLAIN
            lastHint = ""
            stage = TurnStage.Ready
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): TurnState {
        stage = TurnStage.Failed
        this.reason = reason
        lastMark = TurnMark.FAILED
        lastHint = "turn-failed"
        return state
    }

    private fun onReset(): TurnState {
        state = TurnState(false, 0, 0, 0, false)
        configured = false
        reason = ""
        lastMark = TurnMark.PLAIN
        lastHint = ""
        stage = TurnStage.Empty
        return state
    }
}
