package io.legado.app.core.host.notefilter

/**
 * 筛选器组合迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 类型条件：类型集为空表示不限；非空只保留命中类型；
 * - ② 关键词条件：关键词为空串表示不限；非空要求正文包含该词；
 * - ③ 两条件取交集，同时满足才算命中；
 * - ④ hitCount 恒等于命中列表长度；
 * - ⑤ conditionCount = 生效类型条件（0/1）+ 生效关键词条件（0/1）；
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 穷尽。
 */
class NoteFilterHost {

    /** 当前筛选快照（不可变，外部只读）。 */
    var state: FilterState = FilterState.Empty(REASON_EMPTY, emptySet(), "")
        private set

    /** 宿主显式四态。 */
    var stage: FilterStage = FilterStage.Empty
        private set

    /** Empty / Failed 携带的原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: FilterMark = FilterMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NoteFilterStats = NoteFilterStats.Empty
        private set

    /** 装配后的全量批注（已排序、已去重、已拒收非法坐标）。 */
    private var raw: List<FilterEntry> = emptyList()

    /** 类型过滤集；空集表示不限类型。 */
    private var kindFilter: Set<NoteFilterKind> = emptySet()

    /** 关键词；空串表示不限关键词。 */
    private var keyword: String = ""

    /**
     * 事件入口。
     * 为什么清洗、类型与关键词交集判定收口在本入口：全量条目去重拒收与命中快照只随本入口推进，
     * 外部不就地改筛选集或关键词，同一批条目重复装载结论一致，复位只清当前条目与条件而累计台账不清零。
     */
    fun dispatch(event: FilterEvent): FilterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is FilterEvent.DataReady -> onDataReady(event.list)
            is FilterEvent.DataMissing -> onDataMissing(event.reason)
            is FilterEvent.ApplyKind -> onApplyKind(event.set)
            is FilterEvent.ApplyKeyword -> onApplyKeyword(event.word)
            FilterEvent.ClearFilter -> onClearFilter()
            FilterEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<FilterEntry>) {
        if (stage == FilterStage.Failed) {
            markInvalid()
            return
        }
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<FilterEntry>()
        var deduped = 0
        var rejected = 0
        for (entry in list) {
            if (entry.chapterIndex < 0 || entry.offset < 0) {
                rejected += 1
                continue
            }
            if (!seen.add(entry.id)) {
                deduped += 1
                continue
            }
            kept.add(entry)
        }
        raw = kept.sortedWith(compareBy({ it.chapterIndex }, { it.offset }, { it.id }))
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + rejected,
            dedupedCount = stats.dedupedCount + deduped,
        )
        publish(rejected, deduped)
    }

    private fun onApplyKind(set: Set<NoteFilterKind>) {
        if (stage == FilterStage.Failed) {
            markInvalid()
            return
        }
        kindFilter = set
        lastMark = FilterMark.PLAIN
        reason = ""
        publish(0, 0)
    }

    private fun onApplyKeyword(word: String) {
        if (stage == FilterStage.Failed) {
            markInvalid()
            return
        }
        keyword = word
        lastMark = FilterMark.PLAIN
        reason = ""
        publish(0, 0)
    }

    private fun onClearFilter() {
        if (stage == FilterStage.Failed) {
            markInvalid()
            return
        }
        kindFilter = emptySet()
        keyword = ""
        lastMark = FilterMark.PLAIN
        reason = ""
        publish(0, 0)
    }

    private fun onReset() {
        raw = emptyList()
        kindFilter = emptySet()
        keyword = ""
        stage = FilterStage.Empty
        reason = REASON_RESET
        state = FilterState.Empty(REASON_RESET, emptySet(), "")
        lastMark = FilterMark.PLAIN
    }

    private fun onDataMissing(reason: String) {
        raw = emptyList()
        kindFilter = emptySet()
        keyword = ""
        stage = FilterStage.Failed
        this.reason = reason
        state = FilterState.Failed(reason)
        lastMark = FilterMark.INVALID
    }

    private fun publish(rejected: Int, deduped: Int) {
        val hits = raw.filter { matches(it) }
        val conditionCount = conditionCount()
        if (raw.isEmpty()) {
            stage = FilterStage.Empty
            reason = REASON_EMPTY
            state = FilterState.Empty(REASON_EMPTY, kindFilter, keyword)
            lastMark = FilterMark.PLAIN
            return
        }
        if (hits.isEmpty()) {
            stage = FilterStage.Empty
            reason = REASON_NO_MATCH
            state = FilterState.Empty(REASON_NO_MATCH, kindFilter, keyword)
            lastMark = FilterMark.PLAIN
            return
        }
        val degraded = rejected > 0 || deduped > 0
        if (degraded) {
            stage = FilterStage.Degraded
            reason = ""
            state = FilterState.Degraded(
                hits = hits,
                hitCount = hits.size,
                activeKinds = kindFilter,
                keyword = keyword,
                conditionCount = conditionCount,
                issue = ISSUE_DEGRADED,
            )
            lastMark = FilterMark.DEGRADED
        } else {
            stage = FilterStage.Ready
            reason = ""
            state = FilterState.Ready(
                hits = hits,
                hitCount = hits.size,
                activeKinds = kindFilter,
                keyword = keyword,
                conditionCount = conditionCount,
            )
            lastMark = FilterMark.PLAIN
        }
    }

    private fun matches(entry: FilterEntry): Boolean {
        val kindOk = kindFilter.isEmpty() || entry.kind in kindFilter
        val keywordOk = keyword.isEmpty() || entry.text.contains(keyword)
        return kindOk && keywordOk
    }

    private fun conditionCount(): Int {
        val kindCondition = if (kindFilter.isEmpty()) 0 else 1
        val keywordCondition = if (keyword.isEmpty()) 0 else 1
        return kindCondition + keywordCondition
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = FilterMark.INVALID
    }

    companion object {
        /** 零条目的原因码。 */
        const val REASON_EMPTY: String = "NO_ENTRIES"

        /** 筛选零命中的原因码。 */
        const val REASON_NO_MATCH: String = "NO_MATCH"

        /** 复位后的原因码。 */
        const val REASON_RESET: String = "RESET"

        /** 有拒收或去重的损耗说明。 */
        const val ISSUE_DEGRADED: String = "REJECTED_OR_DEDUPED"
    }
}
