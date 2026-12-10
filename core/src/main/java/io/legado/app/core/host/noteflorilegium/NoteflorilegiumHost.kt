package io.legado.app.core.host.noteflorilegium

/**
 * 选集生成状态机（纯 JVM，可单测；不读系统钟）。
 * 三档分组：bookId / chapterId / 天序号（atMs 整除一天毫秒数）；组内权重降序、
 * 时刻新者优先，每组取上限条；上限任一 <1 判 Failed；含跳过非法条目转 Degraded。
 */
class NoteflorilegiumHost {

    private var source: List<FlorilegiumEntry> = emptyList()
    private var selection: FlorilegiumSelection =
        FlorilegiumSelection(emptyList(), emptyList(), emptyList())
    private var stage: FlorilegiumStage = FlorilegiumStage.Empty
    private val recorder = NoteflorilegiumStatsRecorder()

    /**
     * 投递事件，返回生成回执。
     * 为什么三档分组、组内排序截断与非法上限判定收口在本入口：选集与四态迁移只随本入口推进，
     * 外部不就地改参选条目或上限值，同一批源摘注重复生成结论一致，复位只清当前选集而累计台账不清零。
     */
    fun accept(event: FlorilegiumEvent): FlorilegiumResult {
        recorder.recordEvent()
        return when (event) {
            is FlorilegiumEvent.DataReady -> onDataReady(event.entries)
            is FlorilegiumEvent.Compile -> onCompile(event.bookCap, event.chapterCap, event.timeCap)
            is FlorilegiumEvent.Reset -> onReset()
        }
    }

    /** 当前选集只读清单。 */
    fun selection(): FlorilegiumSelection = selection

    /** 当前宿主四态。 */
    fun stage(): FlorilegiumStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): NoteflorilegiumStats = recorder.snapshot()

    private fun onDataReady(entries: List<FlorilegiumEntry>): FlorilegiumResult {
        source = entries
        selection = FlorilegiumSelection(emptyList(), emptyList(), emptyList())
        stage = if (entries.isEmpty()) FlorilegiumStage.Empty else FlorilegiumStage.Ready
        return FlorilegiumResult(selection, FlorilegiumMark.Ok, null)
    }

    private fun onCompile(bookCap: Int, chapterCap: Int, timeCap: Int): FlorilegiumResult {
        if (bookCap < 1 || chapterCap < 1 || timeCap < 1) {
            stage = FlorilegiumStage.Failed
            recorder.recordInvalid()
            return FlorilegiumResult(selection, FlorilegiumMark.Invalid, "选辑上限须 ≥1")
        }
        if (source.isEmpty()) {
            stage = FlorilegiumStage.Empty
            return FlorilegiumResult(selection, FlorilegiumMark.EmptySource, "无源摘注")
        }
        val valid = source.filter { isValid(it) }
        val skipped = source.size - valid.size
        if (skipped > 0) {
            recorder.recordInvalid()
        }
        val byBook = pick(valid, bookCap) { it.bookId }
        val byChapter = pick(valid, chapterCap) { it.chapterId }
        val byTime = pick(valid, timeCap) { dayKey(it.atMs) }
        selection = FlorilegiumSelection(byBook, byChapter, byTime)
        recorder.recordCompiled()
        recorder.recordEntries(valid.size)
        recorder.recordDropped(valid.size - byBook.size)
        val capped = byBook.size < valid.size || byChapter.size < valid.size || byTime.size < valid.size
        stage = if (skipped > 0) FlorilegiumStage.Degraded else FlorilegiumStage.Ready
        val mark = if (capped) FlorilegiumMark.Capped else FlorilegiumMark.Ok
        return FlorilegiumResult(selection, mark, null)
    }

    private fun onReset(): FlorilegiumResult {
        source = emptyList()
        selection = FlorilegiumSelection(emptyList(), emptyList(), emptyList())
        stage = FlorilegiumStage.Empty
        return FlorilegiumResult(selection, FlorilegiumMark.Ok, null)
    }

    /** 分组内排序截断；组序保持首次出现顺序，名次从 0 起。 */
    private fun pick(
        entries: List<FlorilegiumEntry>,
        cap: Int,
        key: (FlorilegiumEntry) -> String,
    ): List<PickedEntry> {
        val groups = LinkedHashMap<String, MutableList<FlorilegiumEntry>>()
        for (entry in entries) {
            groups.getOrPut(key(entry)) { mutableListOf() }.add(entry)
        }
        val out = mutableListOf<PickedEntry>()
        for ((groupKey, list) in groups) {
            val sorted = list.sortedWith(
                compareByDescending<FlorilegiumEntry> { it.weight }
                    .thenByDescending { it.atMs },
            )
            sorted.take(cap).forEachIndexed { index, entry ->
                out.add(PickedEntry(entry.id, groupKey, index))
            }
        }
        return out
    }

    private fun isValid(entry: FlorilegiumEntry): Boolean =
        entry.bookId.isNotBlank() && entry.chapterId.isNotBlank() && entry.text.isNotBlank()

    private fun dayKey(atMs: Long): String = (atMs / DAY_MS).toString()

    companion object {
        /** 一天毫秒数；天序号只做整除分组，不引 java.time。 */
        const val DAY_MS: Long = 24L * 60L * 60L * 1000L
    }
}

/** 状态机回执：当前选集 + 判定标记 + 可读原因。 */
data class FlorilegiumResult(
    val selection: FlorilegiumSelection,
    val mark: FlorilegiumMark,
    val reason: String?,
)
