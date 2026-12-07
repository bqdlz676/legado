package io.legado.app.core.host.readingcolophon

/**
 * 尾记摘要宿主（纯 JVM，可单测）。
 *
 * 汇总口径（对应派单主题：分页阅读的节奏与手感 · 尾记）：
 * - totalQuire / totalPage / totalChars 为各记录求和；totalChapter 为不同章号计数；
 * - 平均每页字数 = totalChars / totalPage（整除，页为 0 时记 0，不做浮点兜底）；
 * - 任一计数为负的记录整条丢弃，记 INVALID，不进入汇总；
 * - Finish 只落时刻戳，不改汇总；零记录 Finish 仍落 Empty。
 */
class ReadingcolophonHost {

    /** 当前尾记快照（不可变，外部只读）。 */
    var state: ColophonState = ColophonState(emptyList(), 0, 0, 0, 0, 0, 0)
        private set

    /** 宿主显式四态。 */
    var stage: ColophonStage = ColophonStage.Empty
        private set

    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ColophonMark = ColophonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcolophonStats = ReadingcolophonStats.Empty
        private set

    /** 已收录的有效记录。 */
    private val entries: MutableList<ColophonEntry> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ColophonEvent): ColophonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is ColophonEvent.Record -> onRecord(event.entry)
            is ColophonEvent.Finish -> onFinish(event.nowMs)
            is ColophonEvent.EntryMissing -> onMissing(event.reason)
            ColophonEvent.Reset -> onReset()
        }
        return state
    }

    private fun onRecord(entry: ColophonEntry) {
        val valid = entry.chapterIndex >= 0 &&
            entry.quireCount >= 0 &&
            entry.pageCount >= 0 &&
            entry.charCount >= 0
        if (!valid) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                discardedCount = stats.discardedCount + 1,
            )
            lastMark = ColophonMark.INVALID
            reason = "记录计数为负，整条丢弃"
            return
        }
        entries.add(entry)
        val snapshot = recompute(finishedAtMs = state.finishedAtMs)
        stats = stats.copy(
            entryCount = entries.size,
            chapterCount = snapshot.totalChapter,
        )
        stage = ColophonStage.Ready
        reason = null
        lastMark = ColophonMark.PLAIN
        state = snapshot
    }

    private fun onFinish(nowMs: Long) {
        stats = stats.copy(finishCount = stats.finishCount + 1)
        state = recompute(finishedAtMs = nowMs)
        stage = if (entries.isEmpty()) ColophonStage.Empty else ColophonStage.Ready
        reason = null
        lastMark = ColophonMark.PLAIN
    }

    private fun onMissing(reason: String) {
        stage = ColophonStage.Failed
        this.reason = reason
        lastMark = ColophonMark.PLAIN
        state = recompute(finishedAtMs = state.finishedAtMs)
    }

    private fun onReset() {
        stage = ColophonStage.Empty
        reason = null
        lastMark = ColophonMark.PLAIN
        entries.clear()
        state = ColophonState(emptyList(), 0, 0, 0, 0, 0, 0)
    }

    /** 按当前记录重算汇总快照；平均每页字数整除，零页记 0。 */
    private fun recompute(finishedAtMs: Long): ColophonState {
        val quire = entries.sumOf { it.quireCount }
        val page = entries.sumOf { it.pageCount }
        val chars = entries.sumOf { it.charCount }
        val chapter = entries.map { it.chapterIndex }.distinct().size
        val avg = if (page > 0) chars / page else 0
        return ColophonState(
            entries = entries.toList(),
            totalQuire = quire,
            totalPage = page,
            totalChapter = chapter,
            totalChars = chars,
            avgCharsPerPage = avg,
            finishedAtMs = finishedAtMs,
        )
    }
}
