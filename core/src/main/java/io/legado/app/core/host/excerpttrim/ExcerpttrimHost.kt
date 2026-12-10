package io.legado.app.core.host.excerpttrim

/**
 * 摘录清洗宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 清洗口径：
 * - 逐行去首尾空白；去掉整段首尾的空行；连续多个空行只保留一个。
 * - 省略号各种写法（单 / 多个省略号字符、三点以上英文句点、三点以上句号）
 *   统一为规范中文省略号「……」。
 * - 改动处数 = 首尾空白修正 + 被合并的多余空行 + 被统一的省略号。
 * - 原始或清洗后为空：进 Empty 态；改动偏重（达到降级阈值）：进 Degraded 态；
 *   其余正常放行进 Ready 态。
 */
class ExcerpttrimHost {

    private companion object {
        /** 改动处数达到该阈值判为重修降级。 */
        const val DEGRADE_AT = 5
    }

    private val recorder = ExcerpttrimStatsRecorder()

    private var initialized = false
    private var current: TrimStage = TrimStage.Empty
    private var last: TrimmedState = blankState(0L)

    /**
     * 事件入口：壳层只把原始摘录翻译成封闭事件，清洗口径与改动计数收口在本宿主。
     * 先分派到清洗或复位分支，便于把空摘录与复位事件一并纳入观测打点。
     */
    fun accept(event: TrimEvent): TrimmedState = when (event) {
        is TrimEvent.Report -> report(event.raw, event.nowMs)
        TrimEvent.Reset -> onReset()
    }

    /** 上报一段待清洗摘录。 */
    fun report(raw: String, nowMs: Long): TrimmedState {
        recorder.recordEvent()
        if (raw.isBlank()) {
            recorder.recordEmpty()
            current = TrimStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val hadOuterTrim = raw != raw.trim()
        val trimmedLines = raw.split("\n").map { it.trim() }
        val core = stripEdgeBlanks(trimmedLines)
        if (core.isEmpty()) {
            recorder.recordEmpty()
            current = TrimStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val collapsed = ArrayList<String>()
        var extraBlanks = 0
        var prevBlank = false
        for (line in core) {
            if (line.isEmpty()) {
                if (prevBlank) {
                    extraBlanks++
                } else {
                    collapsed.add(line)
                    prevBlank = true
                }
            } else {
                collapsed.add(line)
                prevBlank = false
            }
        }
        var ellipsis = 0
        val joined = collapsed.joinToString("\n")
        val cleaned = ELLIPSIS.replace(joined) {
            ellipsis++
            "……"
        }
        val changes = (if (hadOuterTrim) 1 else 0) + extraBlanks + ellipsis
        val lineCount = if (cleaned.isEmpty()) 0 else cleaned.split("\n").size
        if (changes > 0) {
            recorder.recordRepaired()
        }
        if (ellipsis > 0) {
            recorder.recordEllipsisFixed()
        }
        when {
            changes >= DEGRADE_AT -> {
                recorder.recordDegraded()
                current = TrimStage.Degraded
            }
            changes == 0 -> {
                recorder.recordReady()
                current = TrimStage.Ready
            }
            else -> current = TrimStage.Ready
        }
        initialized = true
        last = TrimmedState(cleaned, changes, lineCount, nowMs)
        return last
    }

    private fun stripEdgeBlanks(lines: List<String>): List<String> {
        var start = 0
        while (start < lines.size && lines[start].isEmpty()) {
            start++
        }
        var end = lines.size - 1
        while (end >= start && lines[end].isEmpty()) {
            end--
        }
        if (start > end) {
            return emptyList()
        }
        return lines.subList(start, end + 1)
    }

    /** 当前清洗只读结果。 */
    fun state(): TrimmedState = last

    /** 当前宿主显式状态。 */
    fun stage(): TrimStage = if (!initialized) TrimStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): ExcerpttrimStats = recorder.snapshot()

    private fun onReset(): TrimmedState {
        initialized = false
        current = TrimStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): TrimmedState = TrimmedState("", 0, 0, nowMs)

    private val ELLIPSIS = Regex("…+|\\.{3,}|。{3,}")
}
