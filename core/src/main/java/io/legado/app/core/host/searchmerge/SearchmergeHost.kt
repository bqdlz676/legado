package io.legado.app.core.host.searchmerge

/** 同书多源归并状态机（纯 JVM，可单测；不读系统钟）。正本取信息最全者，并列时简介更长、来源字典序更靠前。 */
class SearchmergeHost {

    private var entries: List<MergeEntry> = emptyList()
    private var report: MergeReport = MergeReport(emptyList(), 0)
    private var stage: MergeStage = MergeStage.Empty
    private val recorder = SearchmergeStatsRecorder()

    /** 投递事件，返回归并报告回执。 */
    fun accept(event: MergeEvent): MergeResult {
        recorder.recordEvent()
        return when (event) {
            is MergeEvent.DataReady -> onDataReady(event.entries)
            is MergeEvent.Compile -> onCompile()
            is MergeEvent.Reset -> onReset()
        }
    }

    /** 当前报告只读快照。 */
    fun report(): MergeReport = report

    /** 当前宿主四态。 */
    fun stage(): MergeStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): SearchmergeStats = recorder.snapshot()

    private fun onDataReady(entries: List<MergeEntry>): MergeResult {
        this.entries = entries
        stage = if (entries.isEmpty()) MergeStage.Empty else MergeStage.Ready
        return MergeResult(report, MergeMark.Ok, null)
    }

    private fun onCompile(): MergeResult {
        if (entries.isEmpty()) {
            stage = MergeStage.Empty
            return MergeResult(report, MergeMark.EmptySource, "无源多源条目")
        }
        val valid = entries.filter { it.bookId.isNotBlank() && it.source.isNotBlank() }
        val skipped = entries.size - valid.size
        report = merge(valid)
        recorder.recordEntries(valid.size)
        recorder.recordInvalid(skipped)
        recorder.recordBooks(report.books.size, report.copies, distinctSourceCount(valid))
        return when {
            valid.isEmpty() -> {
                stage = MergeStage.Failed
                MergeResult(report, MergeMark.Invalid, "条目全为非法空白")
            }
            skipped > 0 -> {
                stage = MergeStage.Degraded
                MergeResult(report, MergeMark.Degraded, "含被剔除的非法条目")
            }
            else -> {
                stage = MergeStage.Ready
                MergeResult(report, MergeMark.Ok, null)
            }
        }
    }

    private fun onReset(): MergeResult {
        entries = emptyList()
        report = MergeReport(emptyList(), 0)
        stage = MergeStage.Empty
        return MergeResult(report, MergeMark.Ok, null)
    }

    /** 纯函数归并：入参有效条目，出参有序报告；不持有外部状态。 */
    fun merge(entries: List<MergeEntry>): MergeReport {
        val groups = LinkedHashMap<String, MutableList<MergeEntry>>()
        for (entry in entries) {
            groups.getOrPut(entry.bookId) { mutableListOf() }.add(entry)
        }
        val books = groups.entries.map { (id, list) ->
            val ordered = list.sortedWith(
                compareByDescending<MergeEntry> { fullness(it) }
                    .thenByDescending { it.description?.length ?: 0 }
                    .thenBy { it.source },
            )
            val canonical = ordered.first()
            val sources = list.map { it.source }.distinct().size
            MergeBook(id, canonical, list.size - 1, sources)
        }.sortedBy { it.bookId }
        val copies = books.sumOf { it.copyCount }
        return MergeReport(books, copies)
    }

    private fun fullness(entry: MergeEntry): Int {
        var score = 0
        if (entry.title.isNotBlank()) {
            score += 1
        }
        if (entry.author.isNotBlank()) {
            score += 1
        }
        if (!entry.description.isNullOrBlank()) {
            score += 1
        }
        return score
    }

    private fun distinctSourceCount(entries: List<MergeEntry>): Int =
        entries.map { it.source }.distinct().size
}

/** 状态机回执：当前报告 + 判定标记 + 可读原因。 */
data class MergeResult(
    val report: MergeReport,
    val mark: MergeMark,
    val reason: String?,
)
