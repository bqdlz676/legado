package io.legado.app.core.host.bookmarkmark

import io.legado.app.core.host.bookmarkmark.Bookmark
import io.legado.app.core.host.bookmarkmark.BookmarkMarkStats
import io.legado.app.core.host.bookmarkmark.MarkEvent
import io.legado.app.core.host.bookmarkmark.MarkMark
import io.legado.app.core.host.bookmarkmark.MarkStage
import io.legado.app.core.host.bookmarkmark.MarkState

/**
 * 书签增删状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §4 判据）：
 * - 默认上限 [DEFAULT_MAX]；达上限后 Add 拒绝并记 REJECTED；
 * - 同一 (chapterIndex, offset) 重复添加只保留一条，覆盖旧 note，计 deduped，不占新位；
 * - Remove 不存在的 id 不动作，记 INVALID；
 * - 排序按 (chapterIndex, offset) 升序，相等时按 id 字典序，保证确定性；
 * - Rename 备注超长截断并记 CLAMPED；note 为 null 与空串等价，视为无注；
 * - 四态：Ready / Degraded（有重复已合并）/ Empty（零书签）/ Failed；Reset 清空并回默认上限。
 */
class BookmarkMarkHost {

    /** 当前书签快照（不可变，外部只读）。 */
    var state: MarkState = MarkState(emptyList(), DEFAULT_MAX)
        private set

    /** 宿主显式状态。 */
    var stage: MarkStage = MarkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MarkMark = MarkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookmarkMarkStats = BookmarkMarkStats.Empty
        private set

    /** 确定性排序后的书签列表。 */
    private var bookmarks: List<Bookmark> = emptyList()

    /** 书签上限。 */
    private var max: Int = DEFAULT_MAX

    /** 事件入口。 */
    fun dispatch(event: MarkEvent): MarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is MarkEvent.DataReady -> onDataReady(event.list)
            is MarkEvent.DataMissing -> onDataMissing(event.reason)
            is MarkEvent.Add -> onAdd(event.bookmark)
            is MarkEvent.Remove -> onRemove(event.id)
            is MarkEvent.Rename -> onRename(event.id, event.note)
            MarkEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(raw: List<Bookmark>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Bookmark>()
        var deduped = 0
        for (bm in raw) {
            val key = bm.chapterIndex.toString() + ":" + bm.offset.toString()
            if (!seen.add(key)) {
                deduped += 1
                continue
            }
            kept.add(bm)
        }
        val sorted = sortBookmarks(kept)
        val overflow = (sorted.size - max).coerceAtLeast(0)
        bookmarks = if (sorted.size > max) sorted.take(max) else sorted
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            rejectedCount = stats.rejectedCount + overflow,
            degradedCount = stats.degradedCount + if (deduped > 0) 1 else 0,
        )
        when {
            bookmarks.isEmpty() -> {
                stage = MarkStage.Empty
                lastMark = MarkMark.PLAIN
            }
            deduped > 0 -> {
                stage = MarkStage.Degraded
                lastMark = MarkMark.DEGRADED
            }
            else -> {
                stage = MarkStage.Ready
                lastMark = MarkMark.PLAIN
            }
        }
        reason = null
        publish()
    }

    private fun onAdd(bookmark: Bookmark): MarkState {
        val existing = bookmarks.firstOrNull {
            it.chapterIndex == bookmark.chapterIndex && it.offset == bookmark.offset
        }
        if (existing != null) {
            // 同位置重复：保留旧槽位与旧 id，仅覆盖备注，不占新位。
            val updated = existing.copy(note = normalizeNote(bookmark.note).first)
            bookmarks = sortBookmarks(bookmarks - existing + updated)
            stats = stats.copy(
                dedupedCount = stats.dedupedCount + 1,
                degradedCount = stats.degradedCount + 1,
            )
            lastMark = MarkMark.DEGRADED
            reason = null
            publish()
            return state
        }
        if (bookmarks.size >= max) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = MarkMark.REJECTED
            reason = null
            return state
        }
        val normalized = bookmark.copy(note = normalizeNote(bookmark.note).first)
        bookmarks = sortBookmarks(bookmarks + normalized)
        lastMark = MarkMark.PLAIN
        reason = null
        publish()
        return state
    }

    private fun onRemove(id: String): MarkState {
        if (bookmarks.none { it.id == id }) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MarkMark.INVALID
            reason = null
            return state
        }
        bookmarks = bookmarks.filterNot { it.id == id }
        lastMark = MarkMark.PLAIN
        reason = null
        publish()
        return state
    }

    private fun onRename(id: String, note: String?): MarkState {
        val existing = bookmarks.firstOrNull { it.id == id }
        if (existing == null) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MarkMark.INVALID
            reason = null
            return state
        }
        val (normalized, clamped) = normalizeNote(note)
        bookmarks = sortBookmarks(bookmarks - existing + existing.copy(note = normalized))
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) MarkMark.CLAMPED else MarkMark.PLAIN
        reason = null
        publish()
        return state
    }

    private fun onReset() {
        bookmarks = emptyList()
        max = DEFAULT_MAX
        stage = MarkStage.Empty
        lastMark = MarkMark.PLAIN
        reason = null
        publish()
    }

    private fun onDataMissing(reason: String) {
        bookmarks = emptyList()
        max = DEFAULT_MAX
        stage = MarkStage.Failed
        this.reason = reason
        lastMark = MarkMark.INVALID
        publish()
    }

    /** 备注归一：null 与空白串等价为无注；超长截断并回告是否截断。 */
    private fun normalizeNote(note: String?): Pair<String?, Boolean> {
        if (note == null) return null to false
        val trimmed = note.trim()
        if (trimmed.isEmpty()) return null to false
        if (trimmed.length > NOTE_MAX) return trimmed.take(NOTE_MAX) to true
        return trimmed to false
    }

    /** 确定性排序：章节下标 → 章内偏移 → id 字典序。 */
    private fun sortBookmarks(list: List<Bookmark>): List<Bookmark> =
        list.sortedWith(compareBy({ it.chapterIndex }, { it.offset }, { it.id }))

    private fun publish() {
        state = MarkState(bookmarks = bookmarks, max = max)
    }

    companion object {
        /** 默认书签上限。 */
        const val DEFAULT_MAX: Int = 50

        /** 备注最大字符数。 */
        const val NOTE_MAX: Int = 500
    }
}
