package io.legado.app.core.host.ttsword

/**
 * 句内进度状态机（纯 JVM，可单测；不读系统钟、不碰平台类型）。
 * 光标命中句段后给出句内进度 0–1000；越界夹紧到最近有效句段，进度随之夹紧。
 */
class TtswordHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: TtswordState = TtswordState(
        segments = emptyList(),
        cursor = 0,
        currentIndex = -1,
        curStart = 0,
        curEnd = 0,
        progress = 0,
        clamped = false,
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: TtswordStage = TtswordStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtswordStats = TtswordStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: TtswordEvent): TtswordState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TtswordEvent.LoadSegments -> onLoadSegments(event.segments)
            is TtswordEvent.Move -> onMove(event.cursor, event.nowMs)
            TtswordEvent.Reset -> onReset()
        }
    }

    private fun onLoadSegments(segments: List<WordSegment>): TtswordState {
        for (segment in segments) {
            if (segment.end < segment.start) {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                reason = "segment end before start"
                lastHint = "invalid-range"
                stage = TtswordStage.Failed
                return state
            }
        }
        stats = stats.copy(segmentCount = stats.segmentCount + segments.size)
        state = state.copy(
            segments = segments,
            currentIndex = -1,
            curStart = 0,
            curEnd = 0,
            progress = 0,
            clamped = false,
            loaded = true,
        )
        reason = ""
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onMove(cursor: Int, nowMs: Long): TtswordState {
        if (!state.loaded) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastHint = "no-context"
            reason = "move before segments loaded"
            state = state.copy(cursor = cursor, lastEventMs = nowMs)
            return state
        }
        if (state.segments.isEmpty()) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastHint = "no-segment"
            reason = "segment list is empty"
            state = state.copy(cursor = cursor, lastEventMs = nowMs)
            return state
        }
        val located = locate(cursor)
        val segment = state.segments[located.index]
        val progress = progressOf(segment, cursor)
        if (located.clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
        }
        state = state.copy(
            segments = state.segments,
            cursor = cursor,
            currentIndex = located.index,
            curStart = segment.start,
            curEnd = segment.end,
            progress = progress,
            clamped = located.clamped,
            loaded = true,
            lastEventMs = nowMs,
        )
        reason = ""
        lastHint = if (located.clamped) "cursor-clamped" else ""
        refreshStage(located.clamped)
        return state
    }

    /** 命中句段；越界返回最近句段并置夹紧标记。 */
    private fun locate(cursor: Int): Located {
        val segments = state.segments
        for (i in segments.indices) {
            val segment = segments[i]
            if (cursor >= segment.start && cursor < segment.end) {
                return Located(i, false)
            }
        }
        for (i in 0 until segments.size - 1) {
            if (segments[i].end == cursor && segments[i + 1].start == cursor) {
                return Located(i + 1, false)
            }
        }
        if (cursor < segments.first().start) return Located(0, true)
        if (cursor > segments.last().end) return Located(segments.size - 1, true)
        return Located(segments.size - 1, false)
    }

    /** 句内进度：整数运算，结果夹到 0–1000。 */
    private fun progressOf(segment: WordSegment, cursor: Int): Int {
        if (segment.end <= segment.start) return 0
        val raw = (cursor - segment.start) * PROGRESS_MAX / (segment.end - segment.start)
        return when {
            raw < 0 -> 0
            raw > PROGRESS_MAX -> PROGRESS_MAX
            else -> raw
        }
    }

    private fun onReset(): TtswordState {
        state = TtswordState(
            segments = emptyList(),
            cursor = 0,
            currentIndex = -1,
            curStart = 0,
            curEnd = 0,
            progress = 0,
            clamped = false,
            loaded = false,
            lastEventMs = 0L,
        )
        stage = TtswordStage.Empty
        reason = ""
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(clamped: Boolean = false) {
        if (stage == TtswordStage.Failed) return
        stage = when {
            !state.loaded -> TtswordStage.Empty
            state.segments.isEmpty() -> TtswordStage.Empty
            clamped -> TtswordStage.Degraded
            else -> TtswordStage.Ready
        }
    }

    /** 命中中间结果：下标与夹紧标记。 */
    private data class Located(val index: Int, val clamped: Boolean)
}
