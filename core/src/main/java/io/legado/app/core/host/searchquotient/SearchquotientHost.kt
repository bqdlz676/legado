package io.legado.app.core.host.searchquotient

/** 搜索质量指标状态机（纯 JVM，可单测；不读系统钟）。总库数为零走 Empty，计数为负走 Failed，缺位次或越界走 Degraded。 */
class SearchquotientHost {

    private var input: QuotientInput? = null
    private var summary: QuotientSummary = QuotientSummary(0f, 0f, 0, 0, null)
    private var stage: QuotientStage = QuotientStage.Empty
    private val recorder = SearchquotientStatsRecorder()

    /** 投递事件，返回指标汇总回执。 */
    fun accept(event: QuotientEvent): QuotientResult {
        recorder.recordEvent()
        return when (event) {
            is QuotientEvent.DataReady -> onDataReady(event.input)
            is QuotientEvent.Compile -> onCompile()
            is QuotientEvent.Reset -> onReset()
        }
    }

    /** 当前汇总只读快照。 */
    fun summary(): QuotientSummary = summary

    /** 当前宿主四态。 */
    fun stage(): QuotientStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): SearchquotientStats = recorder.snapshot()

    private fun onDataReady(input: QuotientInput): QuotientResult {
        this.input = input
        stage = QuotientStage.Ready
        return QuotientResult(summary, QuotientMark.Ok, null)
    }

    private fun onCompile(): QuotientResult {
        val current = input ?: return emptyResult("未提供指标输入")
        if (current.hits < 0 || current.total < 0) {
            stage = QuotientStage.Failed
            recorder.recordInvalid()
            return QuotientResult(summary, QuotientMark.Invalid, "命中数或总库数为负")
        }
        if (current.total == 0) {
            stage = QuotientStage.Empty
            return QuotientResult(summary, QuotientMark.EmptySource, "总库数为零，缺分母")
        }
        summary = evaluate(current)
        recorder.recordComputed()
        val rank = current.rank
        val missingRank = rank == null
        val outOfRange = rank != null && rank < 1
        val overflow = current.hits > current.total
        return when {
            missingRank || outOfRange -> {
                stage = QuotientStage.Degraded
                recorder.recordMissingRank()
                QuotientResult(summary, QuotientMark.Degraded, "缺首条命中位次或位次非法")
            }
            overflow -> {
                stage = QuotientStage.Degraded
                QuotientResult(summary, QuotientMark.Degraded, "命中数超过总库数")
            }
            else -> {
                stage = QuotientStage.Ready
                QuotientResult(summary, QuotientMark.Ok, null)
            }
        }
    }

    private fun onReset(): QuotientResult {
        input = null
        summary = QuotientSummary(0f, 0f, 0, 0, null)
        stage = QuotientStage.Empty
        return QuotientResult(summary, QuotientMark.Ok, null)
    }

    fun evaluate(input: QuotientInput): QuotientSummary {
        val recall = if (input.total > 0) input.hits.toFloat() / input.total else 0f
        val rank = input.rank
        val reciprocal = if (rank != null && rank >= 1) 1f / rank else 0f
        return QuotientSummary(recall, reciprocal, input.hits, input.total, input.rank)
    }

    private fun emptyResult(reason: String): QuotientResult {
        stage = QuotientStage.Empty
        return QuotientResult(summary, QuotientMark.EmptySource, reason)
    }
}

/** 状态机回执：当前汇总 + 判定标记 + 可读原因。 */
data class QuotientResult(
    val summary: QuotientSummary,
    val mark: QuotientMark,
    val reason: String?,
)
