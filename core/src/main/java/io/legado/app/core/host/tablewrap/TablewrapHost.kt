package io.legado.app.core.host.tablewrap

/**
 * 单元格断行状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 半角字符（0x20–0x7E）记 1 单位，其余全角记 2 单位 ② 按列宽单位贪心折行，放不下就换行
 * ③ 单字超宽仍独占一行硬拆 ④ 实际行数超过 maxLines 记 truncated 并落 Degraded
 * ⑤ 列宽单位非正 / 行数上限为负判 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class TablewrapHost {

    var state: WrapState = WrapState(emptyList(), 0L)
        private set
    var stage: TablewrapStage = TablewrapStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: TablewrapMark = TablewrapMark.PLAIN
        private set
    var stats: TablewrapStats = TablewrapStats.Empty
        private set

    private var entries: List<WrappedCell> = emptyList()

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：半全角单位折算、贪心折行与超行截断只此一处改内部断行结果，
     * 外部不就地改行宽与截断标记，保证 Ready/Degraded/Empty/Failed 四态迁移与折行口径一致。
     */
    fun dispatch(event: TablewrapEvent): WrapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TablewrapEvent.Wrap -> onWrap(event.text, event.columnUnits, event.maxLines, event.nowMs)
            is TablewrapEvent.Reset -> onReset()
        }
    }

    private fun onWrap(text: String, columnUnits: Int, maxLines: Int, nowMs: Long): WrapState {
        if (stage == TablewrapStage.Failed) return reject()
        if (columnUnits <= 0) {
            fail("列宽单位非正：columnUnits=$columnUnits")
            return publish(nowMs)
        }
        if (maxLines < 0) {
            fail("行数上限为负：maxLines=$maxLines")
            return publish(nowMs)
        }
        if (text.isEmpty()) {
            entries = emptyList()
            stage = TablewrapStage.Empty
            lastMark = TablewrapMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val lines = breakLines(text, columnUnits)
        val truncated = lines.size > maxLines
        val cell = WrappedCell(lines.size, lines, truncated)
        entries = listOf(cell)
        lastMark = if (truncated) TablewrapMark.TRUNCATED else TablewrapMark.PLAIN
        stage = if (truncated) TablewrapStage.Degraded else TablewrapStage.Ready
        stats = stats.copy(
            wrapCount = stats.wrapCount + 1,
            truncatedCount = stats.truncatedCount + if (truncated) 1 else 0,
            successCount = stats.successCount + 1,
        )
        return publish(nowMs)
    }

    private fun onReset(): WrapState {
        entries = emptyList()
        reason = ""
        stage = TablewrapStage.Empty
        lastMark = TablewrapMark.PLAIN
        return publish(0L)
    }

    private fun breakLines(text: String, columnUnits: Int): List<WrapLine> {
        val lines = mutableListOf<WrapLine>()
        val buf = StringBuilder()
        var units = 0
        for (c in text) {
            val u = unitOf(c)
            if (buf.isNotEmpty() && units + u > columnUnits) {
                lines += WrapLine(buf.toString(), units)
                buf.setLength(0)
                units = 0
            }
            buf.append(c)
            units += u
        }
        if (buf.isNotEmpty()) {
            lines += WrapLine(buf.toString(), units)
        }
        return lines
    }

    private fun unitOf(c: Char): Int = if (c.code in 0x20..0x7E) 1 else 2

    private fun reject(): WrapState {
        lastMark = TablewrapMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = TablewrapStage.Failed
        lastMark = TablewrapMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): WrapState {
        state = WrapState(entries, nowMs)
        return state
    }
}
