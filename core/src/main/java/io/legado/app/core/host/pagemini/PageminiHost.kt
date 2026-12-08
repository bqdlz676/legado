package io.legado.app.core.host.pagemini

/** 迷你进度条状态机（纯 JVM 整数算术，可单测）：当前页映射到 0–1000 游标，章页累计出刻度。 */
class PageminiHost {

    var state: MiniState = MiniState(false, 0, emptyList(), 0)
        private set
    var stage: MiniStage = MiniStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: MiniMark = MiniMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: MiniStats = MiniStats.Empty
        private set

    /** 事件入口：先累计事件总数再分发；失败态保留已有刻度不回滚，越界页码就近夹取到端点。 */
    fun dispatch(event: MiniEvent): MiniState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MiniEvent.Map -> onMap(event.current, event.total, event.chapterPages)
            is MiniEvent.Fail -> onFail(event.reason)
            MiniEvent.Reset -> onReset()
        }
    }

    private fun onMap(current: Int, total: Int, chapterPages: List<Int>): MiniState {
        if (total < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MiniMark.INVALID
            lastHint = "negative-total"
            reason = "mini-total-negative"
            stage = MiniStage.Failed
            return state
        }
        if (total == 0) {
            state = MiniState(false, 0, emptyList(), 0)
            lastMark = MiniMark.EMPTY
            lastHint = "total-zero"
            stage = MiniStage.Empty
            reason = ""
            return state
        }
        var clamped = false
        var cur = current
        if (cur < 0) { cur = 0; clamped = true }
        if (cur > total) { cur = total; clamped = true }
        val thumb = cur * PROGRESS_MAX / total
        val marks = ArrayList<Int>()
        var dropped = 0
        var cumulative = 0
        for (pages in chapterPages) {
            if (pages < 1) {
                dropped += 1
                continue
            }
            cumulative += pages
            val raw = cumulative * PROGRESS_MAX / total
            marks.add(if (raw > PROGRESS_MAX) PROGRESS_MAX else raw)
        }
        val degraded = clamped || dropped > 0
        state = MiniState(true, thumb, marks.toList(), marks.size)
        stats = stats.copy(
            mappedCount = stats.mappedCount + cur,
            marksCount = marks.size,
        )
        if (dropped > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + dropped)
        }
        if (degraded) {
            if (clamped) stats = stats.copy(clampedCount = stats.clampedCount + 1)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = MiniMark.DEGRADED
            lastHint = if (dropped > 0) "chapter-entry-dropped" else "current-clamped"
            stage = MiniStage.Degraded
        } else {
            lastMark = MiniMark.PLAIN
            lastHint = ""
            stage = MiniStage.Ready
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): MiniState {
        stage = MiniStage.Failed
        this.reason = reason
        lastMark = MiniMark.FAILED
        lastHint = "mini-failed"
        return state
    }

    private fun onReset(): MiniState {
        state = MiniState(false, 0, emptyList(), 0)
        reason = ""
        lastMark = MiniMark.PLAIN
        lastHint = ""
        stage = MiniStage.Empty
        return state
    }
}
