package io.legado.app.core.host.cachewarm

import kotlin.math.max
import kotlin.math.min

/** 预取窗口状态机（纯 JVM，可单测）；前后各 N 章，边界截断，负窗口钳到 0。 */
class CachewarmHost {

    var state: WarmState = WarmState(false, 0, 0, WarmDirection.NEUTRAL, emptyList())
        private set
    var stage: WarmStage = WarmStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: WarmMark = WarmMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: WarmStats = WarmStats.Empty
        private set

    private var configured: Boolean = false
    private var beforeN: Int = 0
    private var afterN: Int = 0
    private var hasClamped: Boolean = false

    fun dispatch(event: WarmEvent): WarmState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WarmEvent.Configure -> onConfigure(event.totalChapters, event.beforeN, event.afterN, event.nowMs)
            is WarmEvent.Query -> onQuery(event.currentChapter, event.direction, event.nowMs)
            is WarmEvent.Fail -> onFail(event.reason)
            WarmEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(total: Int, before: Int, after: Int, nowMs: Long): WarmState {
        if (total <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WarmMark.INVALID
            lastHint = "non-positive-total"
            return state
        }
        var clamped = 0
        var b = before
        var a = after
        if (b < 0) { b = 0; clamped += 1 }
        if (a < 0) { a = 0; clamped += 1 }
        if (clamped > 0) {
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
            hasClamped = true
        }
        configured = true
        beforeN = b
        afterN = a
        state = WarmState(true, total, 0, WarmDirection.NEUTRAL, emptyList())
        lastMark = WarmMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onQuery(chapter: Int, direction: WarmDirection, nowMs: Long): WarmState {
        if (!configured) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = WarmMark.REJECTED
            lastHint = "not-configured"
            return state
        }
        if (chapter < 1 || chapter > state.totalChapters) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = state.copy(currentChapter = chapter, direction = direction, planned = emptyList())
            lastMark = WarmMark.INVALID
            lastHint = "chapter-out-of-range"
            refreshStage()
            return state
        }
        val lo = max(1, chapter - beforeN)
        val hi = min(state.totalChapters, chapter + afterN)
        val forward = (chapter + 1..hi).toList()
        val backward = (chapter - 1 downTo lo).toList()
        val planned = when (direction) {
            WarmDirection.FORWARD -> forward + backward
            WarmDirection.BACKWARD -> backward + forward
            WarmDirection.NEUTRAL -> (lo..hi).filter { it != chapter }
        }
        stats = stats.copy(plannedCount = stats.plannedCount + planned.size)
        if (planned.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WarmMark.EMPTY
            lastHint = "empty-window"
        } else {
            lastMark = WarmMark.PLAIN
            lastHint = ""
        }
        state = state.copy(currentChapter = chapter, direction = direction, planned = planned)
        refreshStage()
        return state
    }

    private fun onFail(reason: String): WarmState {
        stage = WarmStage.Failed
        this.reason = reason
        lastMark = WarmMark.FAILED
        lastHint = "warm-failed"
        return state
    }

    private fun onReset(): WarmState {
        state = WarmState(false, 0, 0, WarmDirection.NEUTRAL, emptyList())
        configured = false
        beforeN = 0
        afterN = 0
        hasClamped = false
        reason = ""
        lastMark = WarmMark.PLAIN
        lastHint = ""
        stage = WarmStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == WarmStage.Failed) return
        stage = when {
            !configured || state.planned.isEmpty() -> WarmStage.Empty
            hasClamped -> WarmStage.Degraded
            else -> WarmStage.Ready
        }
    }
}
