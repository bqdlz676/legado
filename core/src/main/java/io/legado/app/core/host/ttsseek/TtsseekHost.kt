package io.legado.app.core.host.ttsseek

/**
 * 点按跳转状态机（纯 JVM，可单测；不读系统钟、不碰平台类型）。
 * 偏移命中区间即给出段 / 句下标；越界回退最近有效位置并置 fallback 标记。
 */
class TtsseekHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: TtsseekState = TtsseekState(
        ranges = emptyList(),
        target = SeekTarget.Empty,
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: TtsseekStage = TtsseekStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtsseekStats = TtsseekStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: TtsseekEvent): TtsseekState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TtsseekEvent.LoadRanges -> onLoadRanges(event.ranges)
            is TtsseekEvent.Seek -> onSeek(event.offset, event.nowMs)
            TtsseekEvent.Reset -> onReset()
        }
    }

    private fun onLoadRanges(ranges: List<SeekRange>): TtsseekState {
        for (range in ranges) {
            if (range.end < range.start || range.paraIndex < 0 || range.sentenceIndex < 0) {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                reason = "seek range invalid"
                lastHint = "invalid-range"
                stage = TtsseekStage.Failed
                return state
            }
        }
        stats = stats.copy(rangeCount = stats.rangeCount + ranges.size)
        state = state.copy(ranges = ranges, target = SeekTarget.Empty, loaded = true)
        reason = ""
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onSeek(offset: Int, nowMs: Long): TtsseekState {
        if (!state.loaded) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastHint = "no-context"
            reason = "seek before ranges loaded"
            state = state.copy(lastEventMs = nowMs)
            return state
        }
        if (state.ranges.isEmpty()) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastHint = "no-range"
            reason = "range list is empty"
            state = state.copy(lastEventMs = nowMs)
            return state
        }
        val target = locate(offset)
        if (target.fallback) {
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
        }
        state = state.copy(ranges = state.ranges, target = target, loaded = true, lastEventMs = nowMs)
        reason = ""
        lastHint = if (target.fallback) "offset-clamped" else ""
        refreshStage(target.fallback)
        return state
    }

    /** 命中区间；越界回退最近有效位置并置 fallback。 */
    private fun locate(offset: Int): SeekTarget {
        val ranges = state.ranges
        for (range in ranges) {
            if (offset >= range.start && offset < range.end) {
                return SeekTarget(range.paraIndex, range.sentenceIndex, range.start, range.end, offset, false)
            }
        }
        for (i in 0 until ranges.size - 1) {
            if (ranges[i].end == offset && ranges[i + 1].start == offset) {
                val next = ranges[i + 1]
                return SeekTarget(next.paraIndex, next.sentenceIndex, next.start, next.end, offset, false)
            }
        }
        val first = ranges.first()
        if (offset < first.start) {
            return SeekTarget(first.paraIndex, first.sentenceIndex, first.start, first.end, first.start, true)
        }
        val last = ranges.last()
        if (offset > last.end) {
            return SeekTarget(last.paraIndex, last.sentenceIndex, last.start, last.end, last.end, true)
        }
        return SeekTarget(last.paraIndex, last.sentenceIndex, last.start, last.end, last.end, false)
    }

    private fun onReset(): TtsseekState {
        state = TtsseekState(ranges = emptyList(), target = SeekTarget.Empty, loaded = false, lastEventMs = 0L)
        stage = TtsseekStage.Empty
        reason = ""
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(fallback: Boolean = false) {
        if (stage == TtsseekStage.Failed) return
        stage = when {
            !state.loaded -> TtsseekStage.Empty
            state.ranges.isEmpty() -> TtsseekStage.Empty
            fallback -> TtsseekStage.Degraded
            else -> TtsseekStage.Ready
        }
    }
}
