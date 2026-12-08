package io.legado.app.core.host.personpanel

import io.legado.app.core.host.personpanel.PanelEvent
import io.legado.app.core.host.personpanel.PanelMark
import io.legado.app.core.host.personpanel.PanelStage
import io.legado.app.core.host.personpanel.PanelState
import io.legado.app.core.host.personpanel.PersonPanelStats
import io.legado.app.core.host.personpanel.PersonRef

/**
 * 人物面板状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §4 判据）：
 * - 同名分组只看 `name`：name 完全相同归一组，组内按首章升序、null 排末，再按 id；
 *   别名不进分组；
 * - 选中 id 唯一；选不存在的 id 记 INVALID，selectedId 不变；
 * - 关系过滤：只显示与锚点人物有直接关系的人（relations 含该 id 或反向包含）；
 *   零结果进 Empty，原因码 [REASON_NO_RELATION]；
 * - 首末章缺失不参与排序计算，保留在列表并计 missingChapter；
 * - 末章小于首章视为数据错，钳成相等并计 clamped，不丢人；
 * - 别名重复只记一次并计 deduped；
 * - 四态：Ready / Degraded（有缺章或钳制）/ Empty / Failed。
 */
class PersonPanelHost {

    /** 当前可见人物快照（不可变，外部只读）。 */
    var state: PanelState = PanelState(emptyList(), emptyMap(), null, null)
        private set

    /** 宿主显式状态。 */
    var stage: PanelStage = PanelStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PanelMark = PanelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PersonPanelStats = PersonPanelStats.Empty
        private set

    /** 原始全量人物（未过关系过滤）。 */
    private var persons: List<PersonRef> = emptyList()

    /** 同名组：name → 组内 id 列表。 */
    private var groups: Map<String, List<String>> = emptyMap()

    /** 当前选中人物 id。 */
    private var selectedId: String? = null

    /** 关系过滤锚点人物 id；null 不过滤。 */
    private var relationFilter: String? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PanelEvent): PanelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is PanelEvent.DataReady -> onDataReady(event.list)
            is PanelEvent.DataMissing -> onDataMissing(event.reason)
            is PanelEvent.Select -> onSelect(event.id)
            is PanelEvent.FilterRelation -> onFilterRelation(event.personId)
            PanelEvent.ClearFilter -> onClearFilter()
            PanelEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<PersonRef>) {
        val kept = mutableListOf<PersonRef>()
        var aliasDup = 0
        var clamped = 0
        var missing = 0
        for (p in list) {
            val distinctAliases = p.aliases.distinct()
            aliasDup += p.aliases.size - distinctAliases.size
            var first = p.firstChapter
            var last = p.lastChapter
            if (first != null && last != null && last < first) {
                // 数据错序：末章早于首章，钳成相等，不丢人。
                last = first
                clamped += 1
            }
            if (first == null || last == null) missing += 1
            kept.add(p.copy(aliases = distinctAliases, firstChapter = first, lastChapter = last))
        }
        persons = kept.sortedWith(compareBy({ it.name }, { it.id }))
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + aliasDup,
            clampedCount = stats.clampedCount + clamped,
            missingChapterCount = stats.missingChapterCount + missing,
        )
        groups = buildGroups(persons)
        stage = PanelStage.Ready
        reason = null
        publish()
    }

    private fun onSelect(id: String) {
        if (stage == PanelStage.Failed) {
            markInvalid()
            return
        }
        if (persons.none { it.id == id }) {
            markInvalid()
            return
        }
        selectedId = id
        lastMark = PanelMark.PLAIN
        reason = null
        publish()
    }

    private fun onFilterRelation(personId: String) {
        if (stage == PanelStage.Failed) {
            markInvalid()
            return
        }
        if (persons.none { it.id == personId }) {
            markInvalid()
            return
        }
        relationFilter = personId
        lastMark = PanelMark.PLAIN
        reason = null
        publish()
    }

    private fun onClearFilter() {
        if (stage == PanelStage.Failed) {
            markInvalid()
            return
        }
        relationFilter = null
        lastMark = PanelMark.PLAIN
        reason = null
        publish()
    }

    private fun onReset() {
        persons = emptyList()
        groups = emptyMap()
        selectedId = null
        relationFilter = null
        stage = PanelStage.Empty
        reason = null
        lastMark = PanelMark.PLAIN
        publish()
    }

    private fun onDataMissing(reason: String) {
        persons = emptyList()
        groups = emptyMap()
        selectedId = null
        relationFilter = null
        stage = PanelStage.Failed
        this.reason = reason
        lastMark = PanelMark.INVALID
        publish()
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = PanelMark.INVALID
    }

    private fun visiblePersons(): List<PersonRef> {
        val anchorId = relationFilter ?: return persons
        val anchor = persons.firstOrNull { it.id == anchorId } ?: return emptyList()
        // 锚点本人不计入「与之有直接关系的人」：否则零关系永远不可能进 Empty 兜底。
        return persons.filter { candidate ->
            anchor.id in candidate.relations || candidate.id in anchor.relations
        }
    }

    private fun publish() {
        val visible = visiblePersons()
        state = PanelState(visible, groups, selectedId, relationFilter)
        if (stage == PanelStage.Failed) return
        when {
            persons.isEmpty() -> {
                stage = PanelStage.Empty
                reason = null
            }
            visible.isEmpty() -> {
                stage = PanelStage.Empty
                reason = REASON_NO_RELATION
            }
            stats.missingChapterCount > 0 || stats.clampedCount > 0 -> {
                stage = PanelStage.Degraded
                reason = null
            }
            else -> {
                stage = PanelStage.Ready
                reason = null
            }
        }
    }

    private fun buildGroups(list: List<PersonRef>): Map<String, List<String>> {
        val byName = list.groupBy { it.name }
        val out = mutableMapOf<String, List<String>>()
        for ((name, members) in byName) {
            if (members.size < 2) continue
            val ids = members.sortedWith(
                compareBy(
                    { it.firstChapter ?: Int.MAX_VALUE },
                    { it.id },
                ),
            ).map { it.id }
            out[name] = ids
        }
        return out
    }

    companion object {
        /** 关系过滤零结果的原因码。 */
        const val REASON_NO_RELATION: String = "NO_RELATION"
    }
}
