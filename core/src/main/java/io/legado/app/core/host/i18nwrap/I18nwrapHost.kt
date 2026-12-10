package io.legado.app.core.host.i18nwrap

/**
 * 中西混排断行包装层（纯 JVM，不读资源文件；事件进结论出）。
 * 判据：① 中文/全角字符宽 2，西文字母数字宽 1 ② 西文单词不在词内断开
 * ③ 避头尾：闭标点不居行首、开标点不居行尾 ④ 单词超宽被迫独占一行记 Degraded
 * ⑤ 行宽随各行实际字符宽刷新 ⑥ 四态收口。
 */
class I18nwrapHost {

    private companion object {
        const val CLOSING = "，。！？、；：」』）】》”’…—"
        const val OPENING = "「『（【《“‘"
    }

    /** 当前断行结论快照（不可变，外部只读）；快照只经事件入口更新，防止旁路改写。 */
    var state: WrapState = WrapState(emptyList(), 0, 0L)
        private set

    /** 宿主显式四态；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var stage: WrapStage = WrapStage.Empty
        private set

    /** Failed 携带的拦截原因；常规态为空串，避免残留上一次失败说明。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记；随事件留痕，便于观测是否超宽溢出或脏数据挡回。 */
    var lastMark: WrapMark = WrapMark.PLAIN
        private set

    /** 累计统计只读快照；统计只做上报，不参与状态迁移判定。 */
    var stats: WrapStats = WrapStats.Empty
        private set

    private var lines: List<WrapLine> = emptyList()
    private var degraded: Boolean = false
    private var maxWidth: Int = 0

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: I18nwrapEvent): WrapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is I18nwrapEvent.Wrap -> onWrap(event.request, event.nowMs)
            is I18nwrapEvent.Reset -> onReset()
        }
    }

    private fun onWrap(request: WrapRequest, nowMs: Long): WrapState {
        if (stage == WrapStage.Failed) return reject()
        if (request.maxWidth <= 0) {
            fail("行宽非正：${request.maxWidth}")
            return publish(nowMs)
        }
        if (request.text.isBlank()) {
            entriesEmpty()
            return publish(nowMs)
        }
        maxWidth = request.maxWidth
        val tokens = tokenize(request.text)
        val laidOut = layout(tokens, request.maxWidth)
        val laidLines = laidOut.first
        val overflow = laidOut.second
        lines = laidLines.filter { it.isNotEmpty() }.mapIndexed { index, line ->
            val joined = line.joinToString("") { it.text }
            val width = line.sumOf { it.width }
            WrapLine(index, joined, width)
        }
        degraded = overflow > 0
        lastMark = if (degraded) WrapMark.OVERFLOW else WrapMark.PLAIN
        stats = stats.copy(
            wrappedCount = stats.wrappedCount + 1,
            overflowCount = stats.overflowCount + overflow,
            lineTotal = stats.lineTotal + lines.size,
        )
        refreshStage()
        return publish(nowMs)
    }

    /** 切词：中文/全角逐字成档，西文连续字母数字成词，空格与标点单独成档。 */
    private fun tokenize(text: String): List<WrapToken> {
        val tokens = mutableListOf<WrapToken>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == ' ' -> {
                    tokens.add(WrapToken(" ", 1, false, false))
                    i += 1
                }
                isCjk(ch) -> {
                    tokens.add(WrapToken(ch.toString(), 2, ch in CLOSING, ch in OPENING))
                    i += 1
                }
                ch.isLetterOrDigit() -> {
                    var j = i
                    while (j < text.length && text[j].isLetterOrDigit()) j += 1
                    val word = text.substring(i, j)
                    tokens.add(WrapToken(word, word.length, false, false))
                    i = j
                }
                else -> {
                    tokens.add(WrapToken(ch.toString(), 1, ch in CLOSING, ch in OPENING))
                    i += 1
                }
            }
        }
        return tokens
    }

    /** 贪心填行；闭标点随上一行，开标点事后挪到下一行行首。 */
    private fun layout(
        tokens: List<WrapToken>,
        maxWidth: Int,
    ): Pair<List<MutableList<WrapToken>>, Int> {
        val laid = mutableListOf<MutableList<WrapToken>>()
        var current = mutableListOf<WrapToken>()
        var width = 0
        var overflow = 0
        for (token in tokens) {
            if (current.isEmpty() && token.text == " ") continue
            if (token.width > maxWidth) {
                if (current.isNotEmpty()) {
                    laid.add(current)
                    current = mutableListOf()
                    width = 0
                }
                laid.add(mutableListOf(token))
                overflow += 1
                continue
            }
            if (current.isEmpty()) {
                current.add(token)
                width = token.width
                continue
            }
            if (width + token.width <= maxWidth) {
                current.add(token)
                width += token.width
            } else if (token.closing) {
                current.add(token)
                width += token.width
                laid.add(current)
                current = mutableListOf()
                width = 0
            } else {
                laid.add(current)
                current = mutableListOf()
                current.add(token)
                width = token.width
            }
        }
        if (current.isNotEmpty()) laid.add(current)
        repairOpening(laid)
        return laid to overflow
    }

    /** 避头尾：行尾开标点挪到下一行行首；挪空的行后续过滤。 */
    private fun repairOpening(lines: MutableList<MutableList<WrapToken>>) {
        var i = 0
        while (i < lines.size - 1) {
            val last = lines[i].last()
            if (last.opening) {
                lines[i].removeAt(lines[i].size - 1)
                lines[i + 1].add(0, last)
            }
            i += 1
        }
    }

    private fun isCjk(ch: Char): Boolean =
        ch in '\u4e00'..'\u9fff' || ch in '\u3000'..'\u303f' || ch in '\uff00'..'\uffef'

    private fun entriesEmpty() {
        lines = emptyList()
        degraded = false
        maxWidth = 0
        stage = WrapStage.Empty
        lastMark = WrapMark.PLAIN
    }

    private fun onReset(): WrapState {
        lines = emptyList()
        degraded = false
        maxWidth = 0
        reason = ""
        stage = WrapStage.Empty
        lastMark = WrapMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == WrapStage.Failed) return
        stage = when {
            lines.isEmpty() -> WrapStage.Empty
            degraded -> WrapStage.Degraded
            else -> WrapStage.Ready
        }
    }

    private fun reject(): WrapState {
        lastMark = WrapMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = WrapStage.Failed
        lastMark = WrapMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): WrapState {
        state = WrapState(lines, maxWidth, nowMs)
        return state
    }

    private data class WrapToken(
        val text: String,
        val width: Int,
        val closing: Boolean,
        val opening: Boolean,
    )
}
