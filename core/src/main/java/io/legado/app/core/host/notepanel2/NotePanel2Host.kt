package io.legado.app.core.host.notepanel2

/**
 * 面板条目装配迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 分组键为章节序号，组按章节号升序；
 * - ② 组内按章内偏移升序；
 * - ③ 每组 [Panel2Group.count] 恒等于组内条目数；
 * - ④ 面板总条目数等于各组条目数之和；
 * - ⑤ 同 id 只保留首条，去重计入 dedupedCount；
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 穷尽。
 *
 * 口径：章节号或偏移为负的条目拒收；Failed 态下再收装配事件记 INVALID，不改既有快照。
 */
class NotePanel2Host {

    /** 当前面板快照（不可变，外部只读）。 */
    var state: Panel2State = Panel2State.Empty(REASON_EMPTY)
        private set

    /** 宿主显式四态。 */
    var stage: Panel2Stage = Panel2Stage.Empty
        private set

    /** Empty / Failed 携带的原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: Panel2Mark = Panel2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NotePanel2Stats = NotePanel2Stats.Empty
        private set

    /** 装配后的全量条目（已排序、已去重、已拒收非法坐标）。 */
    private var raw: List<Panel2Entry> = emptyList()

    /**
     * 事件入口。
     * 为什么去重拒收与章节分组排序收口在本入口：面板分组快照与四态迁移只随本入口推进，
     * 外部不就地改条目表或分组键，同一批条目重复装载结论一致，复位只清当前分组而累计台账不清零。
     */
    fun dispatch(event: Panel2Event): Panel2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is Panel2Event.DataReady -> onDataReady(event.list)
            is Panel2Event.DataMissing -> onDataMissing(event.reason)
            Panel2Event.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<Panel2Entry>) {
        if (stage == Panel2Stage.Failed) {
            markInvalid()
            return
        }
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Panel2Entry>()
        var deduped = 0
        var rejected = 0
        for (entry in list) {
            // 去重判重先于非法校验：被拒收条目仍占位同键，后续同键并入 deduped。
            if (!seen.add(entry.id)) {
                deduped += 1
                continue
            }
            if (entry.chapterIndex < 0 || entry.offset < 0) {
                rejected += 1
                continue
            }
            kept.add(entry)
        }
        raw = sortEntries(kept)
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + rejected,
            dedupedCount = stats.dedupedCount + deduped,
        )
        publish(rejected, deduped)
    }

    private fun onDataMissing(reason: String) {
        raw = emptyList()
        stage = Panel2Stage.Failed
        this.reason = reason
        state = Panel2State.Failed(reason)
        lastMark = Panel2Mark.INVALID
    }

    private fun onReset() {
        raw = emptyList()
        stage = Panel2Stage.Empty
        reason = REASON_RESET
        state = Panel2State.Empty(REASON_RESET)
        lastMark = Panel2Mark.PLAIN
    }

    private fun publish(rejected: Int, deduped: Int) {
        if (raw.isEmpty()) {
            stage = Panel2Stage.Empty
            reason = REASON_EMPTY
            state = Panel2State.Empty(REASON_EMPTY)
            lastMark = Panel2Mark.PLAIN
            return
        }
        val groups = assemble(raw)
        val total = groups.sumOf { it.count }
        val degraded = rejected > 0 || deduped > 0
        if (degraded) {
            stage = Panel2Stage.Degraded
            reason = ""
            state = Panel2State.Degraded(groups, total, ISSUE_DEGRADED)
            lastMark = Panel2Mark.DEGRADED
        } else {
            stage = Panel2Stage.Ready
            reason = ""
            state = Panel2State.Ready(groups, total)
            lastMark = Panel2Mark.PLAIN
        }
    }

    private fun assemble(list: List<Panel2Entry>): List<Panel2Group> {
        val byChapter = LinkedHashMap<Int, MutableList<Panel2Entry>>()
        for (entry in list) {
            val bucket = byChapter.getOrPut(entry.chapterIndex) { mutableListOf() }
            bucket.add(entry)
        }
        return byChapter.entries.sortedBy { it.key }.map { (chapter, entries) ->
            val inner = entries.sortedBy { it.offset }
            Panel2Group(chapter, titleOf(chapter), inner, inner.size)
        }
    }

    private fun sortEntries(list: List<Panel2Entry>): List<Panel2Entry> =
        list.sortedWith(compareBy({ it.chapterIndex }, { it.offset }, { it.id }))

    private fun titleOf(chapterIndex: Int): String = "第${chapterIndex + 1}章"

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = Panel2Mark.INVALID
    }

    companion object {
        /** 零条目的原因码。 */
        const val REASON_EMPTY: String = "NO_ENTRIES"

        /** 复位后的原因码。 */
        const val REASON_RESET: String = "RESET"

        /** 有拒收或去重的损耗说明。 */
        const val ISSUE_DEGRADED: String = "REJECTED_OR_DEDUPED"
    }
}
