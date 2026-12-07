package io.legado.app.core.host.linehanging

/**
 * 标点避头尾状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 行尾开括号（「（《 等）悬挂回上一行，切点前移一位 ② 行首闭标点（。，！？ 等）悬挂到上一行尾，切点后移一位
 * ③ 行尾闭标点与行首闭标点相邻时按连排挤压，切点不动 ④ 首尾同时触发悬挂记冲突 Degraded
 * ⑤ 切点越界判 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class LinehangingHost {

    private companion object {
        val OPEN_BRACKETS = setOf('「', '『', '（', '《', '【', '〈', '〔', '［', '｛')
        val CLOSE_MARKS = setOf(
            '」', '』', '）', '》', '】', '〉', '〕', '］', '｝',
            '。', '，', '、', '！', '？', '；', '：', '”', '’', '…',
        )
    }

    var state: HangingState = HangingState(emptyList(), 0L)
        private set
    var stage: LinehangingStage = LinehangingStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: LinehangingMark = LinehangingMark.PLAIN
        private set
    var stats: LinehangingStats = LinehangingStats.Empty
        private set

    private var entries: List<HangingDecision> = emptyList()
    private var conflict: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LinehangingEvent): HangingState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LinehangingEvent.Analyze -> onAnalyze(event.text, event.cutIndex, event.nowMs)
            is LinehangingEvent.Reset -> onReset()
        }
    }

    private fun onAnalyze(text: String, cutIndex: Int, nowMs: Long): HangingState {
        if (stage == LinehangingStage.Failed) return reject()
        if (cutIndex < 0 || cutIndex > text.length) {
            fail("切点越界：cut=$cutIndex, length=${text.length}")
            return publish(nowMs)
        }
        if (text.isEmpty()) {
            entries = emptyList()
            conflict = false
            stage = LinehangingStage.Empty
            lastMark = LinehangingMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val tail = if (cutIndex > 0) text[cutIndex - 1] else Char(0)
        val head = if (cutIndex < text.length) text[cutIndex] else Char(0)
        val tailKind = kindOf(tail)
        val headKind = kindOf(head)
        var adjusted = cutIndex
        var headAction = HangingAction.Keep
        var tailAction = HangingAction.Keep
        if (tailKind == CharKind.OPEN) {
            tailAction = HangingAction.Hang
            adjusted -= 1
        }
        if (headKind == CharKind.CLOSE && tailKind == CharKind.CLOSE) {
            headAction = HangingAction.Squeeze
        } else if (headKind == CharKind.CLOSE) {
            headAction = HangingAction.Hang
            adjusted += 1
        }
        val bothConflict = tailAction == HangingAction.Hang && headAction == HangingAction.Hang
        val decision = HangingDecision(cutIndex, adjusted, head, tail, headAction, tailAction, bothConflict)
        entries = entries + decision
        conflict = bothConflict
        val hang = headAction == HangingAction.Hang || tailAction == HangingAction.Hang
        val squeeze = headAction == HangingAction.Squeeze
        lastMark = when {
            bothConflict -> LinehangingMark.CONFLICT
            squeeze -> LinehangingMark.SQUEEZE
            hang -> LinehangingMark.HANG
            else -> LinehangingMark.PLAIN
        }
        stats = stats.copy(
            hangCount = stats.hangCount + if (hang) 1 else 0,
            squeezeCount = stats.squeezeCount + if (squeeze) 1 else 0,
            conflictCount = stats.conflictCount + if (bothConflict) 1 else 0,
            successCount = stats.successCount + 1,
        )
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): HangingState {
        entries = emptyList()
        conflict = false
        reason = ""
        stage = LinehangingStage.Empty
        lastMark = LinehangingMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == LinehangingStage.Failed) return
        stage = when {
            entries.isEmpty() -> LinehangingStage.Empty
            conflict -> LinehangingStage.Degraded
            else -> LinehangingStage.Ready
        }
    }

    private fun kindOf(c: Char): CharKind {
        if (c == Char(0)) return CharKind.OTHER
        if (c.isWhitespace()) return CharKind.BLANK
        if (OPEN_BRACKETS.contains(c)) return CharKind.OPEN
        if (CLOSE_MARKS.contains(c)) return CharKind.CLOSE
        return CharKind.OTHER
    }

    private fun reject(): HangingState {
        lastMark = LinehangingMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = LinehangingStage.Failed
        lastMark = LinehangingMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): HangingState {
        state = HangingState(entries, nowMs)
        return state
    }
}
