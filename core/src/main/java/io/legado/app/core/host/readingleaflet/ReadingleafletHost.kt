package io.legado.app.core.host.readingleaflet

import kotlin.math.ceil

/**
 * 单页装填宿主（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，版式校验与行数 / 页尾留白估算收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 首行容量 = charsPerLine - indentChars；段后留白占 paragraphGap 行；
 * 单段超一页钳制到 linesPerPage，落 Degraded；版式越界记 INVALID 并保留旧版式。
 */
class ReadingleafletHost {

    /** 当前装填快照（不可变，外部只读）。 */
    var state: LeafletState = LeafletState(emptyList(), null)
        private set

    /** 宿主显式四态。 */
    var stage: LeafletStage = LeafletStage.Empty
        private set

    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LeafletMark = LeafletMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingleafletStats = ReadingleafletStats.Empty
        private set

    /** 当前生效版式；null 表示尚未应用。 */
    private var style: LeafStyle? = null

    /** 事件入口：先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LeafletEvent): LeafletState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is LeafletEvent.ApplyStyle -> onApplyStyle(event.style)
            is LeafletEvent.FillContent -> onFillContent(event.paragraphs)
            is LeafletEvent.ContentMissing -> onMissing(event.reason)
            LeafletEvent.Reset -> onReset()
        }
        return state
    }

    private fun onApplyStyle(candidate: LeafStyle) {
        val valid = candidate.charsPerLine > 0 &&
            candidate.linesPerPage > 0 &&
            candidate.lineHeight >= 0 &&
            candidate.paragraphGap >= 0 &&
            candidate.indentChars >= 0 &&
            candidate.indentChars < candidate.charsPerLine
        if (!valid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LeafletMark.INVALID
            reason = "版式参数越界"
            return
        }
        style = candidate
        lastMark = LeafletMark.PLAIN
        reason = null
        state = state.copy(style = candidate)
    }

    private fun onFillContent(paragraphs: List<String>) {
        val current = style
        if (current == null) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LeafletMark.INVALID
            reason = "尚未应用版式"
            return
        }
        if (paragraphs.isEmpty()) {
            stage = LeafletStage.Empty
            reason = null
            lastMark = LeafletMark.PLAIN
            state = LeafletState(emptyList(), current)
            stats = stats.copy(paragraphCount = 0, pageCount = 0, tailLineTotal = 0)
            return
        }

        val pages = mutableListOf<LeafPage>()
        var usedLines = 0
        var filledChars = 0
        var wrapped = 0
        var degraded = 0

        fun closePage() {
            val tail = current.linesPerPage - usedLines
            val ratio = if (current.linesPerPage > 0) {
                tail.toDouble() / current.linesPerPage.toDouble()
            } else {
                0.0
            }
            pages.add(LeafPage(pages.size, usedLines, filledChars, tail, ratio))
        }

        for (text in paragraphs) {
            val (lines, chars) = estimate(text, current)
            if (text.length > current.charsPerLine - current.indentChars) wrapped += 1
            var block = lines + current.paragraphGap
            if (block > current.linesPerPage) {
                block = current.linesPerPage
                degraded += 1
            }
            if (usedLines > 0 && usedLines + block > current.linesPerPage) {
                closePage()
                usedLines = 0
                filledChars = 0
            }
            if (usedLines == 0) {
                usedLines = block
                filledChars = chars
            } else {
                usedLines += block
                filledChars += chars
            }
        }
        if (usedLines > 0 || pages.isEmpty()) {
            closePage()
        }

        val tailTotal = pages.sumOf { it.tailLines }
        stats = stats.copy(
            wrappedParagraphCount = stats.wrappedParagraphCount + wrapped,
            paragraphCount = paragraphs.size,
            pageCount = pages.size,
            tailLineTotal = tailTotal,
        )
        stage = if (degraded > 0) LeafletStage.Degraded else LeafletStage.Ready
        reason = null
        lastMark = if (degraded > 0) LeafletMark.DEGRADED else LeafletMark.PLAIN
        state = LeafletState(pages = pages, style = current)
    }

    /** 估算单段占用行数与收录字数；返回 `行数 to 字数`。 */
    private fun estimate(text: String, current: LeafStyle): Pair<Int, Int> {
        val len = text.length
        if (len == 0) return 1 to 0
        val firstCap = current.charsPerLine - current.indentChars
        if (len <= firstCap) return 1 to len
        val rest = len - firstCap
        val restLines = ceil(rest.toDouble() / current.charsPerLine.toDouble()).toInt()
        return (1 + restLines) to len
    }

    private fun onMissing(reason: String) {
        stage = LeafletStage.Failed
        this.reason = reason
        lastMark = LeafletMark.PLAIN
        state = LeafletState(emptyList(), style)
    }

    private fun onReset() {
        stage = LeafletStage.Empty
        reason = null
        lastMark = LeafletMark.PLAIN
        style = null
        state = LeafletState(emptyList(), null)
    }
}
