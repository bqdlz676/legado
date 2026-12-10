package io.legado.app.core.host.i18nterm

/**
 * 术语一致性检查层（纯 JVM，不读资源文件；事件进结论出）。
 * 判据：① 源术语去空白转小写后归组 ② 同组译文去重后多于一种即记不一致
 * ③ 不一致项列出全部变体形态 ④ 空源术语判 Failed ⑤ 条目总数随最新一批刷新 ⑥ 四态收口。
 */
class I18ntermHost {

    /** 当前一致性检查快照（不可变，外部只读）；快照只经事件入口更新，防止旁路改写。 */
    var state: TermState = TermState(emptyList(), 0, 0L)
        private set

    /** 宿主显式四态；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var stage: TermStage = TermStage.Empty
        private set

    /** Failed 携带的拦截原因；常规态为空串，避免残留上一次失败说明。 */
    var reason: String = ""
        private set

    /** 累计统计只读快照；统计只做上报，不参与状态迁移判定。 */
    var stats: TermStats = TermStats.Empty
        private set

    private var conflicts: List<TermConflict> = emptyList()
    private var totalEntries: Int = 0
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: I18ntermEvent): TermState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is I18ntermEvent.Check -> onCheck(event.entries, event.nowMs)
            is I18ntermEvent.Reset -> onReset()
        }
    }

    private fun onCheck(entries: List<TermEntry>, nowMs: Long): TermState {
        if (stage == TermStage.Failed) return reject()
        entries.firstOrNull { it.source.isBlank() }?.let {
            fail("源术语为空")
            return publish(nowMs)
        }
        if (entries.isEmpty()) {
            entriesEmpty()
            return publish(nowMs)
        }
        val groups = LinkedHashMap<String, MutableSet<String>>()
        for (entry in entries) {
            val source = entry.source.trim().lowercase()
            val variant = entry.translation.trim().lowercase()
            groups.getOrPut(source) { LinkedHashSet() }.add(variant)
        }
        conflicts = groups.mapNotNull { (source, variants) ->
            if (variants.size > 1) {
                TermConflict(source, variants.toList(), variants.size)
            } else {
                null
            }
        }
        totalEntries = entries.size
        degraded = conflicts.isNotEmpty()
        val conflictEntries = conflicts.sumOf { it.count }
        stats = stats.copy(
            checkedCount = stats.checkedCount + entries.size,
            conflictGroups = stats.conflictGroups + conflicts.size,
            conflictEntries = stats.conflictEntries + conflictEntries,
        )
        refreshStage()
        return publish(nowMs)
    }

    private fun entriesEmpty() {
        conflicts = emptyList()
        totalEntries = 0
        degraded = false
        stage = TermStage.Empty
    }

    private fun onReset(): TermState {
        conflicts = emptyList()
        totalEntries = 0
        degraded = false
        reason = ""
        stage = TermStage.Empty
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == TermStage.Failed) return
        stage = when {
            conflicts.isEmpty() -> TermStage.Ready
            else -> TermStage.Degraded
        }
    }

    private fun reject(): TermState {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = TermStage.Failed
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): TermState {
        state = TermState(conflicts, totalEntries, nowMs)
        return state
    }
}
