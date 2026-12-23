package io.legado.app.core.host.statreport

/**
 * 报告卡片装配状态机（纯 JVM，可单测；不读系统钟）。
 * 非法值（负上期 / 负本期 / 未知指标）剔除并降级；环比百分比 = (本期 - 上期) * 100 / 上期，
 * 整除截断；上期为零不可比，趋势记 None；装配顺序沿用源指标顺序。
 */
class StatreportHost {

    private val knownIds = setOf("words", "minutes", "books")

    private var metrics: List<ReportMetric> = emptyList()
    private var card: ReportCard = ReportCard(emptyList(), 0)
    private var stage: ReportStage = ReportStage.Empty
    private val recorder = StatreportStatsRecorder()

    /** 投递事件，返回装配回执。 */
    fun accept(event: ReportEvent): ReportResult {
        recorder.recordEvent()
        return when (event) {
            is ReportEvent.DataReady -> onDataReady(event.metrics)
            is ReportEvent.Assemble -> onAssemble()
            is ReportEvent.Reset -> onReset()
        }
    }

    /** 当前卡片只读快照。 */
    fun card(): ReportCard = card

    /** 当前宿主四态。 */
    fun stage(): ReportStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): StatreportStats = recorder.snapshot()

    private fun onDataReady(metrics: List<ReportMetric>): ReportResult {
        this.metrics = metrics
        stage = if (metrics.isEmpty()) ReportStage.Empty else ReportStage.Ready
        return ReportResult(card, ReportMark.Ok, "")
    }

    private fun onAssemble(): ReportResult {
        if (metrics.isEmpty()) {
            stage = ReportStage.Empty
            return ReportResult(card, ReportMark.EmptySource, "无源指标")
        }
        val valid = metrics.filter { isLegal(it) }
        val skipped = metrics.size - valid.size
        if (valid.isEmpty()) {
            card = ReportCard(emptyList(), 0)
            stage = ReportStage.Failed
            recorder.recordInvalid()
            return ReportResult(card, ReportMark.Invalid, "指标全为非法")
        }
        val deltas = valid.map { delta(it) }
        card = ReportCard(deltas, valid.size)
        recorder.settleCard(card)
        recorder.recordSource(valid.size)
        return when {
            skipped > 0 -> {
                stage = ReportStage.Degraded
                ReportResult(card, ReportMark.Degraded, "含被跳过的非法指标")
            }
            else -> {
                stage = ReportStage.Ready
                ReportResult(card, ReportMark.Ok, "")
            }
        }
    }

    private fun onReset(): ReportResult {
        metrics = emptyList()
        card = ReportCard(emptyList(), 0)
        stage = ReportStage.Empty
        return ReportResult(card, ReportMark.Ok, "")
    }

    /** 纯函数环比：单项指标入参，出参环比结果；整数百分比，趋势封闭。 */
    fun delta(metric: ReportMetric): ReportDelta {
        if (metric.previous <= 0) {
            return ReportDelta(metric.metricId, metric.previous, metric.current, 0, Trend.None)
        }
        val diff = metric.current - metric.previous
        val percent = ((diff.toLong() * 100L) / metric.previous.toLong()).toInt()
        val trend = when {
            percent > 0 -> Trend.Up
            percent < 0 -> Trend.Down
            else -> Trend.Flat
        }
        return ReportDelta(metric.metricId, metric.previous, metric.current, percent, trend)
    }

    private fun isLegal(metric: ReportMetric): Boolean {
        return metric.previous >= 0 && metric.current >= 0 && knownIds.contains(metric.metricId)
    }
}
