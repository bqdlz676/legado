package io.legado.app.core.host.layoutscan

/**
 * 正文切块状态机（纯 JVM，可单测；不读系统钟）。
 * 逐行喂入原文：空行作分隔；按对话引号、短行无句末标点、行首缩进识别
 * 引文 / 标题 / 诗行，其余归正文；输出块序列与类型计数。
 */
class LayoutscanHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: ScanState = ScanState(
        blocks = emptyList(),
        blockCount = 0,
        proseCount = 0,
        quoteCount = 0,
        headingCount = 0,
        verseCount = 0,
        configured = false,
        degraded = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: ScanStage = ScanStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScanMark = ScanMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LayoutscanStats = LayoutscanStats.Empty
        private set

    private var headingMax: Int? = null
    private var maxLineLen: Int? = null
    private val blocks: MutableList<ScanBlock> = mutableListOf()
    private var proseCount: Int = 0
    private var quoteCount: Int = 0
    private var headingCount: Int = 0
    private var verseCount: Int = 0
    private var degraded: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: ScanEvent): ScanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ScanEvent.Define -> onDefine(event.headingMax, event.maxLineLen)
            is ScanEvent.FeedLine -> onFeedLine(event.line)
            is ScanEvent.Close -> onClose()
            ScanEvent.Reset -> onReset()
        }
    }

    private fun onDefine(headingMax: Int, maxLineLen: Int): ScanState {
        if (headingMax <= 0 || maxLineLen <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ScanMark.INVALID
            lastHint = "non-positive-threshold"
            stage = ScanStage.Failed
            reason = "threshold must be positive"
            return state
        }
        this.headingMax = headingMax
        this.maxLineLen = maxLineLen
        reason = null
        lastMark = ScanMark.PLAIN
        lastHint = null
        pushState()
        refreshStage()
        return state
    }

    private fun onFeedLine(line: String): ScanState {
        val head = headingMax
        val limit = maxLineLen
        if (head == null || limit == null) {
            lastMark = ScanMark.OFF
            lastHint = "no-threshold"
            return state
        }
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            stats = stats.copy(blankCount = stats.blankCount + 1)
            lastMark = ScanMark.BLANK
            lastHint = "blank-separator"
            return state
        }
        val indent = leadingSpaces(line)
        val kind = classify(trimmed, indent, head)
        val block = ScanBlock(index = blocks.size, text = trimmed, kind = kind, indent = indent)
        blocks.add(block)
        when (kind) {
            BlockKind.PROSE -> proseCount += 1
            BlockKind.QUOTE -> quoteCount += 1
            BlockKind.HEADING -> headingCount += 1
            BlockKind.VERSE -> verseCount += 1
        }
        val overlong = trimmed.length > limit
        if (overlong) {
            degraded = true
            stats = stats.copy(longCount = stats.longCount + 1)
            lastMark = ScanMark.LONG
            lastHint = "overlong-line"
        } else {
            lastMark = markOf(kind)
            lastHint = null
        }
        stats = stats.copy(feedLines = stats.feedLines + 1)
        pushState()
        refreshStage()
        return state
    }

    private fun onClose(): ScanState {
        if (blocks.isEmpty()) {
            lastMark = ScanMark.EMPTY
            lastHint = "no-block"
            return state
        }
        lastMark = ScanMark.PLAIN
        pushState()
        refreshStage()
        return state
    }

    private fun onReset(): ScanState {
        headingMax = null
        maxLineLen = null
        blocks.clear()
        proseCount = 0
        quoteCount = 0
        headingCount = 0
        verseCount = 0
        degraded = false
        state = ScanState(
            blocks = emptyList(),
            blockCount = 0,
            proseCount = 0,
            quoteCount = 0,
            headingCount = 0,
            verseCount = 0,
            configured = false,
            degraded = false,
        )
        stage = ScanStage.Empty
        reason = null
        lastMark = ScanMark.PLAIN
        lastHint = null
        return state
    }

    private fun classify(text: String, indent: Int, headMax: Int): BlockKind {
        if (startsQuote(text)) return BlockKind.QUOTE
        if (text.length <= headMax && !endsSentence(text)) return BlockKind.HEADING
        if (indent >= 2) return BlockKind.VERSE
        return BlockKind.PROSE
    }

    private fun startsQuote(text: String): Boolean {
        val first = text[0]
        return first == '「' || first == '『' || first == '“' || first.code == 34
    }

    private fun endsSentence(text: String): Boolean {
        val last = text[text.length - 1]
        return last == '。' || last == '！' || last == '？' || last == '；' || last == '…'
    }

    private fun leadingSpaces(line: String): Int {
        var n = 0
        while (n < line.length && line[n] == ' ') n += 1
        return n
    }

    private fun markOf(kind: BlockKind): ScanMark = when (kind) {
        BlockKind.PROSE -> ScanMark.PROSE
        BlockKind.QUOTE -> ScanMark.QUOTE
        BlockKind.HEADING -> ScanMark.HEADING
        BlockKind.VERSE -> ScanMark.VERSE
    }

    private fun pushState() {
        state = ScanState(
            blocks = blocks.toList(),
            blockCount = blocks.size,
            proseCount = proseCount,
            quoteCount = quoteCount,
            headingCount = headingCount,
            verseCount = verseCount,
            configured = headingMax != null,
            degraded = degraded,
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == ScanStage.Failed) return
        stage = when {
            headingMax == null -> ScanStage.Empty
            degraded -> ScanStage.Degraded
            blocks.isEmpty() -> ScanStage.Empty
            else -> ScanStage.Ready
        }
    }
}
