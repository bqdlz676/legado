package io.legado.app.core.host.rubyclip

/**
 * 注音裁切状态机（纯 JVM，纯整数运算；事件进结论出）。
 * 判据：① 注音不超正文宽时比例 1000 不截断 ② 超宽时候选比例 = 正文宽×1000/注音宽（整除向下取整）
 * ③ 候选低于可读下限则截断，保留字符数 = 正文宽 / 单字符宽 ④ 截断丢弃数 = 原字符数 − 保留数
 * ⑤ 非正宽或下限越界记 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubyclipHost {

    var state: RubyClipState = RubyClipState(1000, false, 0, 0, 0, 0, 0L)
        private set
    var stage: RubyclipStage = RubyclipStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: RubyClipMark = RubyClipMark.FIT
        private set
    var stats: RubyclipStats = RubyclipStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubyclipEvent): RubyClipState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubyclipEvent.Clip -> onClip(event.rubyWidth, event.textWidth, event.rubyCharCount, event.rubyCharWidth, event.minRatio, event.nowMs)
            is RubyclipEvent.Reset -> onReset()
        }
    }

    private fun onClip(rubyWidth: Int, textWidth: Int, rubyCharCount: Int, rubyCharWidth: Int, minRatio: Int, nowMs: Long): RubyClipState {
        if (stage == RubyclipStage.Failed) return reject()
        if (rubyWidth < 0 || textWidth <= 0 || rubyCharWidth <= 0 || rubyCharCount < 0 || minRatio < 0 || minRatio > 1000) {
            fail("尺寸或下限越界：rubyWidth=$rubyWidth textWidth=$textWidth rubyCharWidth=$rubyCharWidth minRatio=$minRatio")
            return publish(nowMs)
        }
        if (rubyCharCount == 0) {
            stage = RubyclipStage.Empty
            lastMark = RubyClipMark.FIT
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        if (rubyWidth <= textWidth) {
            publishFit(rubyWidth, textWidth, rubyCharCount)
            return publish(nowMs)
        }
        val candidate = (textWidth.toLong() * 1000L / rubyWidth).toInt()
        if (candidate >= minRatio) {
            state = RubyClipState(candidate, false, rubyCharCount, 0, rubyWidth, textWidth, nowMs)
            lastMark = RubyClipMark.SCALED
            stats = stats.copy(
                scaledBatches = stats.scaledBatches + 1,
                successCount = stats.successCount + 1,
            )
            stage = RubyclipStage.Degraded
            return state
        }
        val kept = rubyCharCount.coerceAtMost(textWidth / rubyCharWidth)
        val dropped = rubyCharCount - kept
        state = RubyClipState(minRatio, true, kept, dropped, rubyWidth, textWidth, nowMs)
        lastMark = RubyClipMark.CLIPPED
        stats = stats.copy(
            clippedBatches = stats.clippedBatches + 1,
            successCount = stats.successCount + 1,
        )
        stage = RubyclipStage.Degraded
        return state
    }

    private fun publishFit(rubyWidth: Int, textWidth: Int, rubyCharCount: Int) {
        state = RubyClipState(1000, false, rubyCharCount, 0, rubyWidth, textWidth, 0L)
        lastMark = RubyClipMark.FIT
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = RubyclipStage.Ready
    }

    private fun onReset(): RubyClipState {
        reason = ""
        stage = RubyclipStage.Empty
        lastMark = RubyClipMark.FIT
        return publish(0L)
    }

    private fun reject(): RubyClipState {
        lastMark = RubyClipMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubyclipStage.Failed
        lastMark = RubyClipMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): RubyClipState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
