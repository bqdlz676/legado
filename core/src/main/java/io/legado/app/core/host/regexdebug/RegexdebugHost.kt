package io.legado.app.core.host.regexdebug

/**
 * 命中上下文映射宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 映射口径：
 * - 样本为空：进 Empty 态，窗口三段全空，不兜底。
 * - 区间非法（负下标、起讫颠倒、越界）：进 Failed 态，原区间归零。
 * - 前窗取命中前最多 [WINDOW] 字，后窗取命中后最多 [WINDOW] 字；任一侧
 *   不足窗口即判 CLIPPED，进 Degraded 态。
 * - 高亮下标相对窗口起点：高亮起点等于前窗长度，高亮终点再加上命中文长。
 */
class RegexdebugHost {

    private val recorder = RegexdebugStatsRecorder()

    private var initialized = false
    private var last = DebugResult(
        sample = "",
        span = DebugSpan(0, 0),
        window = DebugWindow("", "", "", 0, 0),
        highlightStart = 0,
        highlightEnd = 0,
        mark = DebugMark.EMPTY,
        nowMs = 0L,
    )

    /** 投递一个映射事件，返回上下文映射结果。 */
    fun accept(event: DebugEvent): DebugResult = when (event) {
        is DebugEvent.Inspect -> inspect(event.sample, event.start, event.end, event.nowMs)
        DebugEvent.Reset -> onReset()
    }

    /** 为样本 [sample] 中 [start, end) 的命中装配前后窗与高亮下标。 */
    fun inspect(sample: String, start: Int, end: Int, nowMs: Long): DebugResult {
        recorder.recordInspect()
        if (sample.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = DebugResult(sample, DebugSpan(0, 0), DebugWindow("", "", "", 0, 0), 0, 0, DebugMark.EMPTY, nowMs)
            return last
        }
        if (start < 0 || end < 0 || start > end || end > sample.length) {
            recorder.recordInvalid()
            initialized = true
            last = DebugResult(sample, DebugSpan(0, 0), DebugWindow("", "", "", 0, 0), 0, 0, DebugMark.INVALID, nowMs)
            return last
        }
        val prefixStart = maxOf(0, start - WINDOW)
        val prefix = sample.substring(prefixStart, start)
        val match = sample.substring(start, end)
        val suffixEnd = minOf(sample.length, end + WINDOW)
        val suffix = sample.substring(end, suffixEnd)
        val clipped = prefix.length < WINDOW || suffix.length < WINDOW
        val window = DebugWindow(prefix, match, suffix, prefix.length, suffix.length)
        val highlightStart = prefix.length
        val highlightEnd = highlightStart + match.length
        val mark = if (clipped) DebugMark.CLIPPED else DebugMark.OK
        if (clipped) recorder.recordClipped()
        initialized = true
        last = DebugResult(sample, DebugSpan(start, end), window, highlightStart, highlightEnd, mark, nowMs)
        return last
    }

    /** 当前映射只读结果。 */
    fun state(): DebugResult = last

    /** 当前宿主显式状态。 */
    fun stage(): DebugStage = when {
        !initialized -> DebugStage.Empty
        last.mark == DebugMark.INVALID -> DebugStage.Failed
        last.mark == DebugMark.EMPTY -> DebugStage.Empty
        last.mark == DebugMark.CLIPPED -> DebugStage.Degraded
        else -> DebugStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RegexdebugStats = recorder.snapshot()

    private fun onReset(): DebugResult {
        initialized = false
        last = DebugResult("", DebugSpan(0, 0), DebugWindow("", "", "", 0, 0), 0, 0, DebugMark.EMPTY, 0L)
        return last
    }

    private companion object {

        /** 单侧上下文窗口字数上限。 */
        const val WINDOW = 20
    }
}
