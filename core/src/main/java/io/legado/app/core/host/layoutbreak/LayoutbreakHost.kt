package io.legado.app.core.host.layoutbreak

/**
 * 断行点计算状态机（纯 JVM，可单测；不读系统钟）。
 * 按每行最大字宽贪心落行；再按禁则收口：行首禁闭标点（带回上行尾），
 * 行尾禁开括号（推到下行首）；单字超宽被迫断行记 Degraded。
 */
class LayoutbreakHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: BreakState = BreakState(
        segments = emptyList(),
        segmentCount = 0,
        breakCount = 0,
        maxWidth = 0,
        oversize = false,
        configured = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BreakStage = BreakStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BreakMark = BreakMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LayoutbreakStats = LayoutbreakStats.Empty
        private set

    private var maxWidth: Int? = null
    private val segments: MutableList<BreakSegment> = mutableListOf()
    private var oversize: Boolean = false
    private var headAdjust: Int = 0
    private var tailAdjust: Int = 0

    /**
     * 事件入口。
     * 为什么阈值校验、贪心落行与禁则调整收口在本入口：行宽边界、行首禁闭与行尾禁开括号的先后顺序只随本入口推进，
     * 外部不就地改行序列，保证同一文本重复规划断点一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: BreakEvent): BreakState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BreakEvent.Define -> onDefine(event.maxWidth)
            is BreakEvent.Plan -> onPlan(event.text, event.widths)
            is BreakEvent.Close -> onClose()
            BreakEvent.Reset -> onReset()
        }
    }

    private fun onDefine(maxWidth: Int): BreakState {
        if (maxWidth <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BreakMark.INVALID
            lastHint = "non-positive-width"
            stage = BreakStage.Failed
            reason = "max width must be positive"
            return state
        }
        this.maxWidth = maxWidth
        reason = null
        lastMark = BreakMark.PLAIN
        lastHint = null
        pushState()
        refreshStage()
        return state
    }

    private fun onPlan(text: String, widths: List<Int>): BreakState {
        val limit = maxWidth
        if (limit == null) {
            lastMark = BreakMark.OFF
            lastHint = "no-limit"
            return state
        }
        if (widths.size != text.length) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BreakMark.INVALID
            lastHint = "width-mismatch"
            stage = BreakStage.Failed
            reason = "widths size must match text length"
            return state
        }
        if (text.isEmpty()) {
            lastMark = BreakMark.EMPTY
            lastHint = "empty-text"
            pushState()
            refreshStage()
            return state
        }
        segments.clear()
        oversize = false
        headAdjust = 0
        tailAdjust = 0
        lastMark = BreakMark.PLAIN
        val n = text.length
        var i = 0
        while (i < n) {
            var j = i
            var w = 0
            while (j < n) {
                val cw = widths[j]
                if (cw <= 0) {
                    stats = stats.copy(invalidCount = stats.invalidCount + 1)
                    lastMark = BreakMark.INVALID
                    lastHint = "non-positive-char-width"
                    stage = BreakStage.Failed
                    reason = "char width must be positive"
                    return state
                }
                if (cw > limit) oversize = true
                if (w + cw > limit && j > i) break
                w += cw
                j += 1
            }
            var movedTail = false
            while (j > i + 1 && isOpenBracket(text[j - 1])) {
                j -= 1
                tailAdjust += 1
                movedTail = true
            }
            var movedHead = false
            while (j < n && isHeadPunct(text[j])) {
                j += 1
                headAdjust += 1
                movedHead = true
            }
            var segWidth = 0
            for (k in i until j) segWidth += widths[k]
            segments.add(BreakSegment(start = i, end = j, width = segWidth))
            i = j
            // 首段落账的 HEAD / TAIL / OVERSIZE 为锁定标记，后续普通行段只回读快照，不覆写。
            val segmentMark = when {
                movedHead -> BreakMark.HEAD
                movedTail -> BreakMark.TAIL
                oversize -> BreakMark.OVERSIZE
                else -> BreakMark.PLAIN
            }
            lastMark = segmentMark
        }
        stats = stats.copy(
            planCount = stats.planCount + 1,
            segmentCount = stats.segmentCount + segments.size,
            headAdjust = stats.headAdjust + headAdjust,
            tailAdjust = stats.tailAdjust + tailAdjust,
            oversizeCount = stats.oversizeCount + if (oversize) 1 else 0,
        )
        pushState()
        refreshStage()
        return state
    }

    private fun onClose(): BreakState {
        if (segments.isEmpty()) {
            lastMark = BreakMark.EMPTY
            lastHint = "no-segment"
            return state
        }
        lastMark = BreakMark.PLAIN
        pushState()
        refreshStage()
        return state
    }

    private fun onReset(): BreakState {
        maxWidth = null
        segments.clear()
        oversize = false
        headAdjust = 0
        tailAdjust = 0
        state = BreakState(
            segments = emptyList(),
            segmentCount = 0,
            breakCount = 0,
            maxWidth = 0,
            oversize = false,
            configured = false,
        )
        stage = BreakStage.Empty
        reason = null
        lastMark = BreakMark.PLAIN
        lastHint = null
        return state
    }

    private fun isHeadPunct(ch: Char): Boolean {
        return ch == '。' || ch == '，' || ch == '！' || ch == '？' || ch == '；' ||
            ch == '：' || ch == '、' || ch == '）' || ch == '】' || ch == '》' ||
            ch == '”' || ch == '』' || ch == '…' || ch == '—'
    }

    private fun isOpenBracket(ch: Char): Boolean {
        return ch == '（' || ch == '【' || ch == '「' || ch == '《' || ch == '“' || ch == '『'
    }

    private fun pushState() {
        state = BreakState(
            segments = segments.toList(),
            segmentCount = segments.size,
            breakCount = if (segments.isEmpty()) 0 else segments.size - 1,
            maxWidth = maxWidth ?: 0,
            oversize = oversize,
            configured = maxWidth != null,
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == BreakStage.Failed) return
        stage = when {
            maxWidth == null -> BreakStage.Empty
            segments.isEmpty() -> BreakStage.Empty
            oversize -> BreakStage.Degraded
            else -> BreakStage.Ready
        }
    }
}
