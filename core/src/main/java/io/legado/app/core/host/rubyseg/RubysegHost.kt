package io.legado.app.core.host.rubyseg

/**
 * 注音与夹注切分状态机（纯 JVM，纯整数运算；事件进结论出）。
 * 判据：① 正文单元按字符顺序占 [i, i+1) 偏移 ② 注音按最大余数法分配，余数逐个补到前若干单元，总和恒等于注音总长
 * ③ 注音多于正文记 SPREAD，少于正文记 SPLIT ④ 双空记 Empty ⑤ 正文空而注音非空记 Failed
 * ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubysegHost {

    var state: RubySegState = RubySegState(emptyList(), 0, 0, 0L)
        private set
    var stage: RubysegStage = RubysegStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: RubySegMark = RubySegMark.ALIGNED
        private set
    var stats: RubysegStats = RubysegStats.Empty
        private set

    private var segments: List<RubySegment> = emptyList()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubysegEvent): RubySegState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubysegEvent.Seg -> onSeg(event.text, event.ruby, event.nowMs)
            is RubysegEvent.Reset -> onReset()
        }
    }

    private fun onSeg(text: String, ruby: String, nowMs: Long): RubySegState {
        if (stage == RubysegStage.Failed) return reject()
        val textLen = text.length
        val rubyLen = ruby.length
        if (textLen == 0 && rubyLen == 0) {
            segments = emptyList()
            stage = RubysegStage.Empty
            lastMark = RubySegMark.ALIGNED
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        if (textLen == 0) {
            fail("正文为空而注音非空：rubyLen=$rubyLen")
            return publish(nowMs)
        }
        val base = rubyLen / textLen
        val remainder = rubyLen % textLen
        val rows = ArrayList<RubySegment>(textLen)
        var cursor = 0
        for (i in 0 until textLen) {
            val width = base + if (i < remainder) 1 else 0
            val start = cursor
            cursor += width
            rows.add(RubySegment(i, i, i + 1, start, start + width, width))
        }
        segments = rows
        val balanced = rubyLen == textLen
        lastMark = when {
            rubyLen > textLen -> RubySegMark.SPREAD
            rubyLen < textLen -> RubySegMark.SPLIT
            else -> RubySegMark.ALIGNED
        }
        stats = stats.copy(
            alignedUnits = stats.alignedUnits + if (balanced) 1 else 0,
            spreadUnits = stats.spreadUnits + if (rubyLen > textLen) 1 else 0,
            splitUnits = stats.splitUnits + if (rubyLen < textLen) 1 else 0,
            successCount = stats.successCount + 1,
        )
        stage = if (balanced) RubysegStage.Ready else RubysegStage.Degraded
        return publish(nowMs)
    }

    private fun onReset(): RubySegState {
        segments = emptyList()
        reason = ""
        stage = RubysegStage.Empty
        lastMark = RubySegMark.ALIGNED
        return publish(0L)
    }

    private fun reject(): RubySegState {
        lastMark = RubySegMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubysegStage.Failed
        lastMark = RubySegMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): RubySegState {
        val rubyChars = segments.sumOf { it.rubyChars }
        state = RubySegState(segments, segments.size, rubyChars, nowMs)
        return state
    }
}
