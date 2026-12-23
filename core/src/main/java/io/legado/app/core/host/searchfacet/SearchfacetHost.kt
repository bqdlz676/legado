package io.legado.app.core.host.searchfacet

import io.legado.app.core.text.order.LabelOrder

/** 三档分面统计状态机（纯 JVM，可单测；不读系统钟）。占比四舍五入到整，空白标签与缺失年份归“未知”。 */
class SearchfacetHost {

    private var items: List<FacetItem> = emptyList()
    private var summary: FacetSummary = FacetSummary(0, emptyList(), emptyList(), emptyList())
    private var stage: FacetStage = FacetStage.Empty
    private val recorder = SearchfacetStatsRecorder()

    /** 投递事件，返回分面汇总回执。 */
    fun accept(event: FacetEvent): FacetResult {
        recorder.recordEvent()
        return when (event) {
            is FacetEvent.DataReady -> onDataReady(event.items)
            is FacetEvent.Compile -> onCompile()
            is FacetEvent.Reset -> onReset()
        }
    }

    /** 当前汇总只读快照。 */
    fun summary(): FacetSummary = summary

    /** 当前宿主四态。 */
    fun stage(): FacetStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): SearchfacetStats = recorder.snapshot()

    private fun onDataReady(items: List<FacetItem>): FacetResult {
        this.items = items
        stage = if (items.isEmpty()) FacetStage.Empty else FacetStage.Ready
        return FacetResult(summary, FacetMark.Ok, null)
    }

    private fun onCompile(): FacetResult {
        if (items.isEmpty()) {
            stage = FacetStage.Empty
            return FacetResult(summary, FacetMark.EmptySource, "无源结果条目")
        }
        val valid = items.filter { it.bookId.isNotBlank() }
        val skipped = items.size - valid.size
        summary = facet(valid)
        recorder.recordItems(valid.size)
        recorder.recordInvalid(skipped)
        recorder.recordBuckets(summary.sources.size, summary.categories.size, summary.years.size)
        return when {
            valid.isEmpty() -> {
                stage = FacetStage.Failed
                FacetResult(summary, FacetMark.Invalid, "条目全为非法空白 id")
            }
            skipped > 0 -> {
                stage = FacetStage.Degraded
                FacetResult(summary, FacetMark.Degraded, "含被剔除的非法条目")
            }
            else -> {
                stage = FacetStage.Ready
                FacetResult(summary, FacetMark.Ok, null)
            }
        }
    }

    private fun onReset(): FacetResult {
        items = emptyList()
        summary = FacetSummary(0, emptyList(), emptyList(), emptyList())
        stage = FacetStage.Empty
        return FacetResult(summary, FacetMark.Ok, null)
    }

    /** 纯函数分面：入参有效条目，出参三档汇总；不持有外部状态。 */
    fun facet(items: List<FacetItem>): FacetSummary {
        val total = items.size
        val sourceBuckets = bucket(items.map { normalize(it.source) }, total)
        val categoryBuckets = bucket(items.map { normalize(it.category) }, total)
        val yearBuckets = bucket(items.map { it.year?.toString() ?: UNKNOWN }, total)
        return FacetSummary(total, sourceBuckets, categoryBuckets, yearBuckets)
    }

    private fun bucket(labels: List<String>, total: Int): List<FacetBucket> {
        val counts = LinkedHashMap<String, Int>()
        for (label in labels) {
            counts[label] = (counts[label] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenComparator { a, b -> LabelOrder.compare(a.key, b.key) },
            )
            .map { FacetBucket(it.key, it.value, percent(it.value, total)) }
    }

    /** 整数四舍五入：(count*100 + total/2) / total；总数为零记 0。 */
    private fun percent(count: Int, total: Int): Int =
        if (total <= 0) 0 else (count * 100 + total / 2) / total

    private fun normalize(label: String): String =
        if (label.isBlank()) UNKNOWN else label

    companion object {

        /** 空白标签与缺失年份的兜底桶名。 */
        const val UNKNOWN: String = "未知"
    }
}

/** 状态机回执：当前汇总 + 判定标记 + 可读原因。 */
data class FacetResult(
    val summary: FacetSummary,
    val mark: FacetMark,
    val reason: String?,
)
