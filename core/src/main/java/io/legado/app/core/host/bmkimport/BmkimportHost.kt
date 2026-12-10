package io.legado.app.core.host.bmkimport

/** 最近一次事件的处置标记；对外只读，不对外暴露动作。 */
enum class BmkimportMark {
    PLAIN,
    ACCEPTED,
    PARTIAL,
    EMPTY,
    FAIL,
}

/**
 * 书签导入迁移器（纯 JVM，可单测）。
 *
 * 解析规则：行式文本按换行拆行，每行按竖线切成三段 `章节|偏移|标题`；
 * 全程字符遍历，不使用正则；任何坏行只记录原因码，不抛异常。
 *
 * 判据对应：
 * - 判据①：合规行解析为书签条目，章节下标、偏移、标题、来源行号齐备；
 * - 判据②：坏行数与空行数分别计数，坏行逐条带跳过原因；
 * - 判据③：分段数错误、非数字、负值、标题空白各有独立原因码；
 * - 判据④：空文本产出空条目列表，占位结果不做 null 兜底；
 * - 判据⑤：行号 1 起编号，原始行文本随坏行记录保留供回查；
 * - 判据⑥：Ready / Degraded(好坏混杂) / Empty(空文本或全空行) / Failed(全坏行)。
 */
class BmkimportHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；由最近一条解析结论推导，调用方取态不必回看历史。 */
    var hostState: BmkimportHostState = BmkimportHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: BmkimportState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BmkimportStats = BmkimportStats.Empty
        private set

    /** 最近一次事件处置标记；只用于观测打点，不回流参与四态推导。 */
    var lastMark: BmkimportMark = BmkimportMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<BmkimportResult> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BmkimportEvent): BmkimportState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BmkimportEvent.Parse -> onParse(event.text, event.nowMs)
            BmkimportEvent.Reset -> onReset()
        }
    }

    private fun onParse(text: String, nowMs: Long): BmkimportState {
        if (text.isEmpty()) {
            stats = stats.copy(emptyInputCount = stats.emptyInputCount + 1)
            val result = placeholderResult(nowMs)
            history.add(result)
            lastMark = BmkimportMark.EMPTY
            lastHint = "import.empty-text"
            refreshHostState()
            state = snapshot()
            return state
        }
        val lines = splitLines(text)
        val entries = mutableListOf<BmkimportEntry>()
        val issues = mutableListOf<BmkimportIssue>()
        var bad = 0
        var empty = 0
        for (index in lines.indices) {
            val lineNumber = index + 1
            val raw = lines[index]
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                empty += 1
                issues.add(issue(lineNumber, BmkimportReason.EMPTY_LINE, raw))
                continue
            }
            val segments = splitByPipe(raw)
            if (segments.size != EXPECTED_SEGMENTS) {
                bad += 1
                issues.add(issue(lineNumber, BmkimportReason.SEGMENT_COUNT, raw))
                continue
            }
            val chapterSeg = segments[0].trim()
            val offsetSeg = segments[1].trim()
            val titleSeg = segments[2].trim()
            val chapterReason = chapterReason(chapterSeg)
            if (chapterReason != BmkimportReason.OK) {
                bad += 1
                issues.add(issue(lineNumber, chapterReason, raw))
                continue
            }
            val offsetReason = offsetReason(offsetSeg)
            if (offsetReason != BmkimportReason.OK) {
                bad += 1
                issues.add(issue(lineNumber, offsetReason, raw))
                continue
            }
            if (titleSeg.isEmpty()) {
                bad += 1
                issues.add(issue(lineNumber, BmkimportReason.TITLE_BLANK, raw))
                continue
            }
            entries.add(
                BmkimportEntry(
                    chapterIndex = parseNumberOrNull(chapterSeg) ?: 0,
                    offset = parseNumberOrNull(offsetSeg) ?: 0,
                    title = titleSeg,
                    sourceLine = lineNumber,
                ),
            )
        }
        val result = BmkimportResult(
            entries = entries.toList(),
            issues = issues.toList(),
            goodLineCount = entries.size,
            badLineCount = bad,
            emptyLineCount = empty,
            checkedAtMs = nowMs,
        )
        history.add(result)
        stats = stats.copy(
            parsedCount = stats.parsedCount + entries.size,
            badCount = stats.badCount + bad,
            emptyLineCount = stats.emptyLineCount + empty,
        )
        lastMark = when {
            entries.isEmpty() && bad == 0 -> BmkimportMark.EMPTY
            entries.isEmpty() -> BmkimportMark.FAIL
            bad > 0 -> BmkimportMark.PARTIAL
            else -> BmkimportMark.ACCEPTED
        }
        lastHint = when {
            entries.isEmpty() && bad == 0 -> "import.all-empty"
            entries.isEmpty() -> "import.all-bad"
            bad > 0 -> "import.partial-bad"
            else -> "import.ok"
        }
        refreshHostState()
        state = snapshot()
        return state
    }

    /** 按换行拆行；行尾回车单独剥除，不计入行内容。 */
    private fun splitLines(text: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        for (index in text.indices) {
            if (text[index] == '\n') {
                out.add(stripCarriage(text.substring(start, index)))
                start = index + 1
            }
        }
        out.add(stripCarriage(text.substring(start)))
        return out
    }

    private fun stripCarriage(line: String): String =
        if (line.endsWith("\r")) line.substring(0, line.length - 1) else line

    /** 竖线分段：字符遍历，连续竖线产出空段，交由后续规则判定。 */
    private fun splitByPipe(line: String): List<String> {
        val segments = mutableListOf<String>()
        var start = 0
        for (index in line.indices) {
            if (line[index] == PIPE_CHAR) {
                segments.add(line.substring(start, index))
                start = index + 1
            }
        }
        segments.add(line.substring(start))
        return segments
    }

    private fun chapterReason(seg: String): BmkimportReason = when {
        isNegative(seg) -> BmkimportReason.CHAPTER_NEGATIVE
        parseNumberOrNull(seg) == null -> BmkimportReason.CHAPTER_NOT_NUMBER
        else -> BmkimportReason.OK
    }

    private fun offsetReason(seg: String): BmkimportReason = when {
        isNegative(seg) -> BmkimportReason.OFFSET_NEGATIVE
        parseNumberOrNull(seg) == null -> BmkimportReason.OFFSET_NOT_NUMBER
        else -> BmkimportReason.OK
    }

    private fun isNegative(seg: String): Boolean = seg.trim().startsWith("-")

    /** 纯数字解析；空串、带符号、含非数字字符一律返回 null。 */
    private fun parseNumberOrNull(seg: String): Int? {
        val trimmed = seg.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        var value = 0
        for (index in trimmed.indices) {
            val ch = trimmed[index]
            if (ch < '0' || ch > '9') {
                return null
            }
            value = value * 10 + (ch - '0')
        }
        return value
    }

    private fun issue(lineNumber: Int, reason: BmkimportReason, raw: String): BmkimportIssue =
        BmkimportIssue(
            lineNumber = lineNumber,
            reason = reason,
            reasonKey = reasonKey(reason),
            raw = raw,
        )

    private fun reasonKey(reason: BmkimportReason): String = when (reason) {
        BmkimportReason.OK -> "import.ok"
        BmkimportReason.EMPTY_LINE -> "import.empty-line"
        BmkimportReason.SEGMENT_COUNT -> "import.segment-count"
        BmkimportReason.CHAPTER_NOT_NUMBER -> "import.chapter-not-number"
        BmkimportReason.CHAPTER_NEGATIVE -> "import.chapter-negative"
        BmkimportReason.OFFSET_NOT_NUMBER -> "import.offset-not-number"
        BmkimportReason.OFFSET_NEGATIVE -> "import.offset-negative"
        BmkimportReason.TITLE_BLANK -> "import.title-blank"
        BmkimportReason.INVALID_INPUT -> "import.invalid-input"
    }

    private fun onReset(): BmkimportState {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = BmkimportMark.PLAIN
        lastHint = ""
        refreshHostState()
        state = snapshot()
        return state
    }

    /** 判据⑥：空文本或全空行为 Empty；全坏行为 Failed；好坏混杂为 Degraded；全好为 Ready。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = BmkimportHostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.goodLineCount == 0 && latest.badLineCount == 0 -> BmkimportHostState.Empty
            latest.goodLineCount == 0 -> BmkimportHostState.Failed
            latest.badLineCount > 0 -> BmkimportHostState.Degraded
            else -> BmkimportHostState.Ready
        }
    }

    private fun snapshot(): BmkimportState = BmkimportState(
        latest = history.lastOrNull() ?: placeholderResult(0L),
        history = history.toList(),
    )

    private fun placeholderResult(nowMs: Long): BmkimportResult = BmkimportResult(
        entries = emptyList(),
        issues = emptyList(),
        goodLineCount = 0,
        badLineCount = 0,
        emptyLineCount = 0,
        checkedAtMs = nowMs,
    )

    private fun emptyState(): BmkimportState = BmkimportState(
        latest = placeholderResult(0L),
        history = emptyList(),
    )

    companion object {
        /** 合规行必须具备的分段数：章节、偏移、标题。 */
        const val EXPECTED_SEGMENTS: Int = 3

        private const val PIPE_CHAR: Char = '|'
    }
}
