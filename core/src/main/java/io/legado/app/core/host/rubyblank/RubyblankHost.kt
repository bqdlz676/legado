package io.legado.app.core.host.rubyblank

/**
 * 注音空态兜底状态机（纯 JVM；事件进结论出）。
 * 判据：① 正文为空优先判 TextEmpty ② 注音为空判 RubyEmpty ③ 行高低于下限判 LineShort
 * ④ 命中空态给出文案键与建议 ⑤ 行高为负判 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubyblankHost {

    var state: RubyBlankState = RubyBlankState(BlankKind.None, "", "", 0L)
        private set
    var stage: RubyblankStage = RubyblankStage.Ready
        private set
    var reason: String = ""
        private set
    var lastMark: RubyBlankMark = RubyBlankMark.OK
        private set
    var stats: RubyblankStats = RubyblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubyblankEvent): RubyBlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubyblankEvent.Assess -> onAssess(event.textEmpty, event.rubyEmpty, event.lineHeight, event.minLineHeight, event.nowMs)
            is RubyblankEvent.Reset -> onReset()
        }
    }

    private fun onAssess(textEmpty: Boolean, rubyEmpty: Boolean, lineHeight: Int, minLineHeight: Int, nowMs: Long): RubyBlankState {
        if (stage == RubyblankStage.Failed) return reject()
        if (lineHeight < 0 || minLineHeight < 0) {
            fail("行高为负：lineHeight=$lineHeight minLineHeight=$minLineHeight")
            return publish(nowMs)
        }
        when {
            textEmpty -> publishBlank(BlankKind.TextEmpty, "ruby.blank.text_empty", "正文为空：请先填写正文，注音排版需依附正文", nowMs)
            rubyEmpty -> publishBlank(BlankKind.RubyEmpty, "ruby.blank.ruby_empty", "注音为空：可补注或临时隐藏注音层", nowMs)
            lineHeight < minLineHeight -> publishBlank(BlankKind.LineShort, "ruby.blank.line_short", "行高不足：建议增大行高或压缩注音单元高度", nowMs)
            else -> publishOk(nowMs)
        }
        return state
    }

    private fun publishBlank(kind: BlankKind, key: String, suggestion: String, nowMs: Long) {
        state = RubyBlankState(kind, key, suggestion, nowMs)
        lastMark = when (kind) {
            BlankKind.TextEmpty -> RubyBlankMark.TEXT_EMPTY
            BlankKind.RubyEmpty -> RubyBlankMark.RUBY_EMPTY
            BlankKind.LineShort -> RubyBlankMark.LINE_SHORT
            BlankKind.None -> RubyBlankMark.OK
        }
        stage = RubyblankStage.Empty
        stats = stats.copy(
            blankBatches = stats.blankBatches + 1,
            successCount = stats.successCount + 1,
        )
    }

    private fun publishOk(nowMs: Long) {
        state = RubyBlankState(BlankKind.None, "", "", nowMs)
        lastMark = RubyBlankMark.OK
        stage = RubyblankStage.Ready
        stats = stats.copy(successCount = stats.successCount + 1)
    }

    private fun onReset(): RubyBlankState {
        reason = ""
        stage = RubyblankStage.Ready
        lastMark = RubyBlankMark.OK
        state = RubyBlankState(BlankKind.None, "", "", 0L)
        return state
    }

    private fun reject(): RubyBlankState {
        lastMark = RubyBlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubyblankStage.Failed
        lastMark = RubyBlankMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): RubyBlankState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
