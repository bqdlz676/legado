package io.legado.app.core.host.bmkexport

/** 最近一次事件的处置标记；私有封闭，不对外暴露动作。 */
enum class BmkexportMark {
    PLAIN,
    ACCEPTED,
    PARTIAL,
    EMPTY,
    FAIL,
}

/**
 * 书签导出迁移器（纯 JVM，可单测）。
 *
 * 行式文本规则：每行 `章节|偏移|标题`，定界符只取竖线；标题内出现的竖线与换行
 * 一律改写为全宽竖线或空格，避免回读时多切一段。
 *
 * 判据对应：
 * - 判据①：书签列表逐章程式化为行式文本，章节下标、偏移、标题三段齐备；
 * - 判据②：行数等于有效书签条数，最大行长取所有行字符长度的最大值；
 * - 判据③：章节下标或偏移为负、标题空白的书签丢弃并计数，不抛异常；
 * - 判据④：标题过长按 [MAX_TITLE_CHARS] 截断，超长不压章内偏移；
 * - 判据⑤：空列表产出空文本与空行数，占位结果不做 null 兜底；
 * - 判据⑥：Ready / Degraded(部分丢弃) / Empty(空列表) / Failed(全部非法)。
 */
class BmkexportHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: BmkexportHostState = BmkexportHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: BmkexportState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BmkexportStats = BmkexportStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: BmkexportMark = BmkexportMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<BmkexportResult> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BmkexportEvent): BmkexportState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BmkexportEvent.Export -> onExport(event.bookmarks, event.nowMs)
            BmkexportEvent.Reset -> onReset()
        }
    }

    private fun onExport(bookmarks: List<BmkexportBookmark>, nowMs: Long): BmkexportState {
        if (bookmarks.isEmpty()) {
            stats = stats.copy(emptyInputCount = stats.emptyInputCount + 1)
            val result = placeholderResult(nowMs)
            history.add(result)
            lastMark = BmkexportMark.EMPTY
            lastHint = "export.empty-list"
            refreshHostState()
            return snapshot()
        }
        val lines = mutableListOf<BmkexportLine>()
        var dropped = 0
        var invalid = 0
        for (bookmark in bookmarks) {
            val verdict = classify(bookmark)
            if (verdict == Classify.INVALID) {
                invalid += 1
                dropped += 1
                continue
            }
            if (verdict == Classify.BLANK_TITLE) {
                dropped += 1
                continue
            }
            val title = sanitizeTitle(bookmark.title)
            val raw = assembleLine(bookmark.chapterIndex, bookmark.offset, title)
            lines.add(
                BmkexportLine(
                    raw = raw,
                    chapterIndex = bookmark.chapterIndex,
                    offset = bookmark.offset,
                    title = title,
                    length = raw.length,
                ),
            )
        }
        val text = joinLines(lines)
        val result = BmkexportResult(
            lines = lines.toList(),
            text = text,
            lineCount = lines.size,
            maxLineLength = maxLineLength(lines),
            droppedCount = dropped,
            invalidCount = invalid,
            checkedAtMs = nowMs,
        )
        history.add(result)
        stats = stats.copy(
            exportedCount = stats.exportedCount + lines.size,
            droppedCount = stats.droppedCount + dropped,
            invalidCount = stats.invalidCount + invalid,
        )
        lastMark = when {
            lines.isEmpty() -> BmkexportMark.FAIL
            dropped > 0 -> BmkexportMark.PARTIAL
            else -> BmkexportMark.ACCEPTED
        }
        lastHint = when {
            lines.isEmpty() -> "export.all-invalid"
            dropped > 0 -> "export.partial-dropped"
            else -> "export.ok"
        }
        refreshHostState()
        return snapshot()
    }

    /** 逐条分类：合法 / 字段非法 / 标题空白。 */
    private fun classify(bookmark: BmkexportBookmark): Classify = when {
        bookmark.chapterIndex < 0 || bookmark.offset < 0 -> Classify.INVALID
        bookmark.title.trim().isEmpty() -> Classify.BLANK_TITLE
        else -> Classify.OK
    }

    /** 拼装单行：章节下标、偏移、标题以竖线定界。 */
    private fun assembleLine(chapterIndex: Int, offset: Int, title: String): String =
        StringBuilder().append(chapterIndex).append(DELIMITER).append(offset)
            .append(DELIMITER).append(title).toString()

    /** 标题净化：去首尾空白；竖线改全宽；回车换行改空格；超长截断。 */
    private fun sanitizeTitle(raw: String): String {
        val trimmed = raw.trim()
        val out = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            when (ch) {
                DELIMITER_CHAR -> out.append(FALLBACK_DELIMITER)
                '\n', '\r' -> out.append(' ')
                else -> out.append(ch)
            }
        }
        if (out.length > MAX_TITLE_CHARS) {
            return out.substring(0, MAX_TITLE_CHARS)
        }
        return out.toString()
    }

    /** 行文本拼接：行间以换行分隔，末尾不留换行。 */
    private fun joinLines(lines: List<BmkexportLine>): String {
        if (lines.isEmpty()) return ""
        val builder = StringBuilder()
        for (index in lines.indices) {
            if (index > 0) builder.append('\n')
            builder.append(lines[index].raw)
        }
        return builder.toString()
    }

    private fun maxLineLength(lines: List<BmkexportLine>): Int {
        var max = 0
        for (line in lines) if (line.length > max) max = line.length
        return max
    }

    private fun onReset(): BmkexportState {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = BmkexportMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：空列表为 Empty；全部丢弃为 Failed；部分丢弃为 Degraded；全有效为 Ready。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = BmkexportHostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.lineCount == 0 && latest.droppedCount == 0 -> BmkexportHostState.Empty
            latest.lineCount == 0 -> BmkexportHostState.Failed
            latest.droppedCount > 0 -> BmkexportHostState.Degraded
            else -> BmkexportHostState.Ready
        }
    }

    private fun snapshot(): BmkexportState {
        state = BmkexportState(
            latest = history.lastOrNull() ?: placeholderResult(0L),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderResult(nowMs: Long): BmkexportResult = BmkexportResult(
        lines = emptyList(),
        text = "",
        lineCount = 0,
        maxLineLength = 0,
        droppedCount = 0,
        invalidCount = 0,
        checkedAtMs = nowMs,
    )

    private fun emptyState(): BmkexportState = BmkexportState(
        latest = placeholderResult(0L),
        history = emptyList(),
    )

    companion object {
        /** 行内定界符。 */
        const val DELIMITER: String = "|"

        /** 标题内竖线被改写后的全宽形态。 */
        const val FALLBACK_DELIMITER: String = "／"

        /** 标题字符上限；超出按前段截断，不追加省略号以保长度可算。 */
        const val MAX_TITLE_CHARS: Int = 120

        private const val DELIMITER_CHAR: Char = '|'
    }

    private enum class Classify {
        OK,
        INVALID,
        BLANK_TITLE,
    }
}
