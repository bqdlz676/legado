package io.legado.app.core.host.syncmark

import io.legado.app.core.host.syncmark.MarkItem
import io.legado.app.core.host.syncmark.MarkState
import io.legado.app.core.host.syncmark.SyncMarkEvent
import io.legado.app.core.host.syncmark.SyncMarkStage
import io.legado.app.core.host.syncmark.SyncMarkStats
import io.legado.app.core.host.syncmark.SyncMarkTag

/**
 * 书签 / 高亮 / 笔记同步状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：[SyncMarkEvent.Mark] 置 dirty=true 并 pendingPush+1；
 * - 判据②：[SyncMarkEvent.ClearDirty] 只对列出的 id 生效，不存在的 id 计 rejected；
 * - 判据③：[SyncMarkEvent.Merge] 同 id 以 createdAtMs 新者胜，平局取远端计 tieRemote，被覆盖方清 dirty；
 * - 判据④：同 id 不同 bookId 视为不同条目（键为 bookId+id），计 keyedByBook；
 * - 判据⑤：pendingPull = 远端中新于本地且未清（dirty）的条数；
 * - 判据⑥：Ready / Degraded(有 tieRemote) / Empty(无标记) / Failed。
 */
class SyncMarkHost {

    /** 内部条目表：复合键 = bookId + 分隔符 + id。 */
    private val entries: MutableMap<String, MarkItem> = LinkedHashMap()

    /** 当前同步快照（不可变，外部只读）。 */
    var state: MarkState = MarkState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SyncMarkStage = SyncMarkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastTag: SyncMarkTag = SyncMarkTag.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SyncMarkStats = SyncMarkStats.Empty
        private set

    /** 降级标记：一旦合并出现平局取远端，持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SyncMarkEvent): MarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SyncMarkEvent.DataReady -> onDataReady(event.items)
            is SyncMarkEvent.DataMissing -> onDataMissing(event.reason)
            is SyncMarkEvent.Mark -> onMark(event.id)
            is SyncMarkEvent.ClearDirty -> onClearDirty(event.ids)
            is SyncMarkEvent.Merge -> onMerge(event.remote)
            SyncMarkEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(items: List<MarkItem>): MarkState {
        entries.clear()
        items.forEach { entries[compositeKey(it.bookId, it.id)] = it }
        val push = items.count { it.dirty }
        state = MarkState(items = snapshotList(), pendingPush = push, pendingPull = 0)
        lastTag = SyncMarkTag.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onDataMissing(reason: String): MarkState {
        this.reason = reason
        stage = SyncMarkStage.Failed
        lastTag = SyncMarkTag.PLAIN
        lastHint = "data-missing"
        return state
    }

    private fun onMark(id: String): MarkState {
        val existing = findById(id)
        if (existing == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastTag = SyncMarkTag.REJECTED
            lastHint = "mark-unknown-id"
            return state
        }
        entries[compositeKey(existing.bookId, existing.id)] = existing.copy(dirty = true)
        state = state.copy(items = snapshotList(), pendingPush = state.pendingPush + 1)
        lastTag = SyncMarkTag.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onClearDirty(ids: List<String>): MarkState {
        for (id in ids) {
            val existing = findById(id)
            if (existing == null) {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                lastTag = SyncMarkTag.REJECTED
                lastHint = "cleardirty-unknown-id"
                continue
            }
            if (existing.dirty) {
                entries[compositeKey(existing.bookId, existing.id)] = existing.copy(dirty = false)
                state = state.copy(pendingPush = maxOf(0, state.pendingPush - 1))
            }
        }
        if (lastTag != SyncMarkTag.REJECTED) {
            lastTag = SyncMarkTag.PLAIN
            lastHint = null
        }
        state = state.copy(items = snapshotList())
        refreshStage()
        return state
    }

    private fun onMerge(remote: List<MarkItem>): MarkState {
        var tieRemote = 0
        var keyedByBook = 0
        var pull = 0
        for (r in remote) {
            val composite = compositeKey(r.bookId, r.id)
            val local = entries[composite]
            if (local == null) {
                // 判据④：同 id 不同 bookId 另立条目。
                val sameIdOtherBook = entries.values.any { it.id == r.id && it.bookId != r.bookId }
                if (sameIdOtherBook) keyedByBook += 1
                entries[composite] = r
                if (r.dirty) pull += 1
            } else if (r.createdAtMs > local.createdAtMs) {
                // 远端更新，覆盖本地；被覆盖方的待推送义务随胜出方状态收口。
                entries[composite] = r
                if (r.dirty) pull += 1
            } else if (r.createdAtMs < local.createdAtMs) {
                // 本地更新，保留本地条目。
            } else {
                // 判据③：平局取远端。
                entries[composite] = r
                tieRemote += 1
            }
        }
        val dirtyTotal = entries.values.count { it.dirty }
        state = state.copy(
            items = snapshotList(),
            pendingPush = dirtyTotal,
            pendingPull = pull,
        )
        stats = stats.copy(
            tieRemoteCount = stats.tieRemoteCount + tieRemote,
            keyedByBookCount = stats.keyedByBookCount + keyedByBook,
        )
        if (tieRemote > 0) {
            degradedSeen = true
            lastTag = SyncMarkTag.TIE_REMOTE
            lastHint = "tie-remote"
        } else if (keyedByBook > 0) {
            lastTag = SyncMarkTag.KEYED_BOOK
            lastHint = "keyed-by-book"
        } else {
            lastTag = SyncMarkTag.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    private fun onReset(): MarkState {
        entries.clear()
        state = MarkState(emptyList(), 0, 0)
        reason = null
        lastTag = SyncMarkTag.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun findById(id: String): MarkItem? =
        entries.values.firstOrNull { it.id == id }

    private fun compositeKey(bookId: String, id: String): String = "$bookId\u0000$id"

    private fun snapshotList(): List<MarkItem> =
        entries.values.sortedWith(compareBy({ it.bookId }, { it.id }, { it.chapterIndex }, { it.pos }))

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SyncMarkStage.Failed) return
        stage = when {
            entries.isEmpty() -> SyncMarkStage.Empty
            degradedSeen -> SyncMarkStage.Degraded
            else -> SyncMarkStage.Ready
        }
    }
}
