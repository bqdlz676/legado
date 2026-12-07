package io.legado.app.core.host.omennote

/**
 * 异象条目状态机迁移器（纯 JVM，可单测）。
 *
 * 归档要点（对应派单主题：异象条目）：
 * - 以「异象 + 出处 + 年份」为合并键；同键重复记录合并，出现次数累加，重复条数计 mergedCount；
 * - 条目保持首次出现顺序；年份缺省（[YEAR_MISSING]）的条目使整体落 Degraded；
 * - 空序列落 Empty；记录源缺失落 Failed。
 */
class OmennoteHost {

    /** 当前归档快照（不可变，外部只读）。 */
    var state: NoteState = NoteState(emptyList(), 0, 0, 0L)
        private set

    /** 宿主显式状态。 */
    var stage: NoteStage = NoteStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: NoteMark = NoteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OmennoteStats = OmennoteStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: OmennoteEvent): NoteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is OmennoteEvent.NoteReady -> onNoteReady(event.items, event.nowMs)
            is OmennoteEvent.NoteMissing -> onNoteMissing(event.reason)
            OmennoteEvent.Reset -> onReset()
        }
        return state
    }

    private fun onNoteReady(items: List<NoteItem>, nowMs: Long) {
        if (items.isEmpty()) {
            state = NoteState(emptyList(), 0, 0, nowMs)
            stage = NoteStage.Empty
            reason = "记录序列为空"
            lastMark = NoteMark.PLAIN
            return
        }
        val merged = LinkedHashMap<String, NoteEntry>()
        var mergedCount = 0
        items.forEach { item ->
            val key = item.omen + KEY_SEPARATOR + item.source + KEY_SEPARATOR + item.year
            val existing = merged[key]
            if (existing != null) {
                merged[key] = existing.copy(occurrence = existing.occurrence + 1)
                mergedCount += 1
            } else {
                merged[key] = NoteEntry(
                    omen = item.omen,
                    source = item.source,
                    year = item.year,
                    response = item.response,
                    occurrence = 1,
                )
            }
        }
        val entries = merged.values.toList()
        val incomplete = entries.count { it.year == YEAR_MISSING }
        state = NoteState(entries, entries.size, mergedCount, nowMs)
        stats = stats.copy(mergedCount = stats.mergedCount + mergedCount)
        stats = stats.copy(entryCount = stats.entryCount + entries.size)
        reason = ""
        when {
            entries.isEmpty() -> {
                stage = NoteStage.Empty
                lastMark = NoteMark.PLAIN
            }
            incomplete > 0 -> {
                stage = NoteStage.Degraded
                lastMark = NoteMark.DEGRADED
            }
            else -> {
                stage = NoteStage.Ready
                lastMark = NoteMark.PLAIN
            }
        }
    }

    private fun onNoteMissing(reason: String) {
        state = NoteState(emptyList(), 0, 0, 0L)
        stage = NoteStage.Failed
        this.reason = reason
        lastMark = NoteMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = NoteState(emptyList(), 0, 0, 0L)
        stage = NoteStage.Empty
        reason = ""
        lastMark = NoteMark.PLAIN
    }

    companion object {
        /** 年份缺省哨兵：纪年为 0 视为年份缺失。 */
        const val YEAR_MISSING: Int = 0

        /** 合并键内部分隔符，不参与展示。 */
        private const val KEY_SEPARATOR: String = "|"
    }
}
