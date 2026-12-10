package io.legado.app.core.host.annotlist

import io.legado.app.core.host.annotlist.AnnotEvent
import io.legado.app.core.host.annotlist.AnnotKind
import io.legado.app.core.host.annotlist.AnnotListStats
import io.legado.app.core.host.annotlist.AnnotMark
import io.legado.app.core.host.annotlist.AnnotStage
import io.legado.app.core.host.annotlist.AnnotState
import io.legado.app.core.host.annotlist.Annotation

/**
 * 批注列表状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §3 判据）：
 * - 类型筛选：kindFilter 空集 = 全部显示；非空只显示命中类型；
 * - 删除两步：[AskDelete] 只置 pendingDelete，列表条数不变；[ConfirmDelete] 才真删；
 *   [CancelDelete] 清空待删且不删任何项；
 * - ConfirmDelete 时 pendingDelete 为 null 记 INVALID，不删任何项；
 * - AskDelete 不存在的 id 记 INVALID，pendingDelete 保持原值不清空；
 * - 同位置多条不同 kind 允许并存；完全同 id 只保留首条并计 deduped；
 * - 排序按 `(bookId, chapterIndex, offset, kind.ordinal)` 升序；
 * - 四态：Ready / Degraded（有去重或非法 id 被拒）/ Empty / Failed。
 */
class AnnotListHost {

    /** 当前可见批注快照（不可变，外部只读）。 */
    var state: AnnotState = AnnotState(emptyList(), emptySet(), null)
        private set

    /** 宿主显式状态。 */
    var stage: AnnotStage = AnnotStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AnnotMark = AnnotMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AnnotListStats = AnnotListStats.Empty
        private set

    /** 原始全量批注（未过类型筛选）。 */
    private var raw: List<Annotation> = emptyList()

    /** 类型过滤集；空集表示全部显示。 */
    private var kindFilter: Set<AnnotKind> = emptySet()

    /** 两步删除确认中的待删 id；null 表示无待删项。 */
    private var pendingDelete: String? = null

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：去重、类型筛选与两步删除只此一处改内部列表，
     * 外部不就地增删批注，保证 Ready/Degraded/Empty/Failed 四态迁移与排序口径一致。
     */
    fun dispatch(event: AnnotEvent): AnnotState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AnnotEvent.DataReady -> onDataReady(event.list)
            is AnnotEvent.DataMissing -> onDataMissing(event.reason)
            is AnnotEvent.FilterKind -> onFilterKind(event.set)
            is AnnotEvent.AskDelete -> onAskDelete(event.id)
            AnnotEvent.ConfirmDelete -> onConfirmDelete()
            AnnotEvent.CancelDelete -> onCancelDelete()
            AnnotEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<Annotation>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Annotation>()
        var deduped = 0
        for (ann in list) {
            if (!seen.add(ann.id)) {
                deduped += 1
                continue
            }
            kept.add(ann)
        }
        raw = sortAnnotations(kept)
        stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        stage = AnnotStage.Ready
        reason = null
        publish()
    }

    private fun onFilterKind(set: Set<AnnotKind>) {
        if (stage == AnnotStage.Failed) {
            markInvalid()
            return
        }
        kindFilter = set
        lastMark = AnnotMark.PLAIN
        reason = null
        publish()
    }

    private fun onAskDelete(id: String) {
        if (stage == AnnotStage.Failed) {
            markInvalid()
            return
        }
        if (raw.none { it.id == id }) {
            // 不存在：INVALID，待删标记保持原值，不许被清空。
            markInvalid()
            return
        }
        pendingDelete = id
        lastMark = AnnotMark.PLAIN
        reason = null
        publish()
    }

    private fun onConfirmDelete() {
        if (stage == AnnotStage.Failed) {
            markInvalid()
            return
        }
        val pending = pendingDelete
        if (pending == null) {
            markInvalid()
            return
        }
        raw = raw.filterNot { it.id == pending }
        pendingDelete = null
        lastMark = AnnotMark.PLAIN
        reason = null
        publish()
    }

    private fun onCancelDelete() {
        pendingDelete = null
        lastMark = AnnotMark.PLAIN
        reason = null
        publish()
    }

    private fun onReset() {
        raw = emptyList()
        kindFilter = emptySet()
        pendingDelete = null
        stage = AnnotStage.Empty
        reason = null
        lastMark = AnnotMark.PLAIN
        publish()
    }

    private fun onDataMissing(reason: String) {
        raw = emptyList()
        kindFilter = emptySet()
        pendingDelete = null
        stage = AnnotStage.Failed
        this.reason = reason
        lastMark = AnnotMark.INVALID
        publish()
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = AnnotMark.INVALID
    }

    private fun matches(ann: Annotation): Boolean =
        kindFilter.isEmpty() || ann.kind in kindFilter

    private fun publish() {
        val visible = raw.filter { matches(it) }
        state = AnnotState(visible, kindFilter, pendingDelete)
        if (stage == AnnotStage.Failed) return
        when {
            raw.isEmpty() -> {
                stage = AnnotStage.Empty
                reason = null
            }
            visible.isEmpty() -> {
                stage = AnnotStage.Empty
                reason = REASON_NO_MATCH
            }
            stats.dedupedCount > 0 || stats.invalidCount > 0 -> {
                stage = AnnotStage.Degraded
                reason = null
            }
            else -> {
                stage = AnnotStage.Ready
                reason = null
            }
        }
    }

    private fun sortAnnotations(list: List<Annotation>): List<Annotation> =
        list.sortedWith(
            compareBy(
                { it.bookId },
                { it.chapterIndex },
                { it.offset },
                { it.kind.ordinal },
            ),
        )

    companion object {
        /** 类型筛选后零结果的原因码。 */
        const val REASON_NO_MATCH: String = "NO_MATCH"
    }
}
