package io.legado.app.core.host.ringstep

/**
 * 同心环压印 · 环阶间隙状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（主题：环距与线宽 → 相邻环间隙、是否粘连、建议线宽）：
 * - 相邻环间隙 gap = 环距 - 线宽；隙 ≤ 线宽判定粘连；
 * - 建议线宽 = 环距 / 2（整除，先判环距非正）；环距 ≤ 2 时建议线宽为 0；
 * - 线宽 > 环距时间隙为负，落 Degraded；四态：Ready / Degraded / Empty / Failed；Reset 清空结果。
 */
class StepHost {

    /** 当前间隙快照（不可变，外部只读）。 */
    var state: StepSnapshot = StepSnapshot(0, 0, 0, false, 0)
        private set

    /** 宿主显式状态。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 携带的原因；常规态为空字符串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StepStats = StepStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = stampOf(event))
        when (event) {
            is StepEvent.Trace -> onTrace(event.spacing, event.lineWidth, event.nowMs)
            is StepEvent.Invalid -> onInvalid(event.reason, event.nowMs)
            StepEvent.Reset -> onReset()
        }
        return state
    }

    private fun stampOf(event: StepEvent): Long = when (event) {
        is StepEvent.Trace -> event.nowMs
        is StepEvent.Invalid -> event.nowMs
        StepEvent.Reset -> 0L
    }

    private fun onTrace(spacing: Int, lineWidth: Int, nowMs: Long) {
        if (spacing < 0 || lineWidth < 0) {
            stage = StepStage.Failed
            reason = "spacing 与 lineWidth 不可为负"
            lastMark = StepMark.INVALID
            publish(spacing, lineWidth, 0, false, 0)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        if (spacing == 0 || lineWidth == 0) {
            stage = StepStage.Empty
            reason = ""
            lastMark = StepMark.EMPTY
            publish(spacing, lineWidth, 0, false, 0)
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return
        }
        val gap = spacing - lineWidth
        val stuck = gap <= lineWidth
        val suggested = if (spacing <= 2) 0 else spacing / 2
        val degraded = lineWidth > spacing || gap < 0
        stage = if (degraded) StepStage.Degraded else StepStage.Ready
        lastMark = when {
            degraded -> StepMark.DEGRADED
            stuck -> StepMark.STUCK
            else -> StepMark.PLAIN
        }
        reason = ""
        publish(spacing, lineWidth, gap, stuck, suggested)
        stats = stats.copy(
            traceCount = stats.traceCount + 1,
            stuckCount = stats.stuckCount + if (stuck) 1 else 0,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            spacingSum = stats.spacingSum + spacing,
            widthSum = stats.widthSum + lineWidth,
        )
    }

    private fun onInvalid(reason: String, nowMs: Long) {
        stage = StepStage.Failed
        this.reason = reason
        lastMark = StepMark.INVALID
        publish(0, 0, 0, false, 0)
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        stage = StepStage.Empty
        reason = ""
        lastMark = StepMark.EMPTY
        publish(0, 0, 0, false, 0)
    }

    private fun publish(spacing: Int, lineWidth: Int, gap: Int, stuck: Boolean, suggestedLineWidth: Int) {
        state = StepSnapshot(
            spacing = spacing,
            lineWidth = lineWidth,
            gap = gap,
            stuck = stuck,
            suggestedLineWidth = suggestedLineWidth,
        )
    }
}
