package io.legado.app.core.host.rubyline

/**
 * 注音行排状态机（纯 JVM，纯整数运算；事件进结论出）。
 * 判据：① 每行可容纳单元数 = 行宽 / 单元宽（整除向下取整）② 纵向富余对半分，余数归下留白
 * ③ 基线偏移 = 上留白 + 单元高 ④ 单元高于行高记 OVERFLOW ⑤ 非正尺寸记 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubylineHost {

    var state: RubyLineState = RubyLineState(emptyList(), 0, 0, 0, 0, 0, 0L)
        private set
    var stage: RubylineStage = RubylineStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: RubyLineMark = RubyLineMark.FIT
        private set
    var stats: RubylineStats = RubylineStats.Empty
        private set

    private var rows: List<RubyLineRow> = emptyList()
    private var capacity: Int = 0
    private var lineCount: Int = 0
    private var topPad: Int = 0
    private var bottomPad: Int = 0
    private var baselineOffset: Int = 0

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubylineEvent): RubyLineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubylineEvent.Line -> onLine(event.unitHeight, event.lineHeight, event.maxWidth, event.unitWidth, event.unitCount, event.nowMs)
            is RubylineEvent.Reset -> onReset()
        }
    }

    private fun onLine(unitHeight: Int, lineHeight: Int, maxWidth: Int, unitWidth: Int, unitCount: Int, nowMs: Long): RubyLineState {
        if (stage == RubylineStage.Failed) return reject()
        if (unitHeight <= 0 || lineHeight <= 0 || maxWidth <= 0 || unitWidth <= 0) {
            fail("存在非正尺寸：unitHeight=$unitHeight lineHeight=$lineHeight maxWidth=$maxWidth unitWidth=$unitWidth")
            return publish(nowMs)
        }
        if (unitCount == 0) {
            rows = emptyList()
            capacity = 0
            lineCount = 0
            topPad = 0
            bottomPad = 0
            baselineOffset = 0
            stage = RubylineStage.Empty
            lastMark = RubyLineMark.FIT
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        capacity = maxWidth / unitWidth
        val slack = lineHeight - unitHeight
        topPad = slack / 2
        bottomPad = slack - topPad
        baselineOffset = topPad + unitHeight
        lineCount = if (capacity > 0) ceilDiv(unitCount, capacity) else 0
        rows = List(lineCount) { i ->
            RubyLineRow(i, capacity, topPad, bottomPad, baselineOffset)
        }
        val overflow = slack < 0
        lastMark = when {
            overflow -> RubyLineMark.OVERFLOW
            slack == 0 -> RubyLineMark.TIGHT
            else -> RubyLineMark.FIT
        }
        stats = stats.copy(
            fitBatches = stats.fitBatches + if (lastMark == RubyLineMark.FIT) 1 else 0,
            tightBatches = stats.tightBatches + if (lastMark == RubyLineMark.TIGHT) 1 else 0,
            overflowBatches = stats.overflowBatches + if (overflow) 1 else 0,
            successCount = stats.successCount + 1,
        )
        stage = when {
            overflow || capacity == 0 -> RubylineStage.Degraded
            else -> RubylineStage.Ready
        }
        return publish(nowMs)
    }

    private fun onReset(): RubyLineState {
        rows = emptyList()
        capacity = 0
        lineCount = 0
        topPad = 0
        bottomPad = 0
        baselineOffset = 0
        reason = ""
        stage = RubylineStage.Empty
        lastMark = RubyLineMark.FIT
        return publish(0L)
    }

    private fun ceilDiv(numerator: Int, denominator: Int): Int {
        val q = numerator / denominator
        return if (numerator % denominator == 0) q else q + 1
    }

    private fun reject(): RubyLineState {
        lastMark = RubyLineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubylineStage.Failed
        lastMark = RubyLineMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): RubyLineState {
        state = RubyLineState(rows, capacity, lineCount, topPad, bottomPad, baselineOffset, nowMs)
        return state
    }
}
