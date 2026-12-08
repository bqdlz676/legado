package io.legado.app.core.host.audiobookmark

import io.legado.app.core.host.audiobookmark.AudioBookmark
import io.legado.app.core.host.audiobookmark.BookmarkEvent
import io.legado.app.core.host.audiobookmark.BookmarkMark
import io.legado.app.core.host.audiobookmark.BookmarkStage
import io.legado.app.core.host.audiobookmark.BookmarkState

/**
 * 听书书签状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 双键去重：同 chapterId + 同 positionMs 保留收录时刻更早者；
 * 临近合并：同章位置间隔严格小于阈值只留位置靠前；非法条目不入表。
 */
class AudiobookmarkHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: BookmarkState = BookmarkState(emptyList(), 0L)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BookmarkStage = BookmarkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookmarkMark = BookmarkMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AudiobookmarkStats = AudiobookmarkStats.Empty
        private set

    private val marks = mutableListOf<AudioBookmark>()
    private var thresholdMs: Long = 0L

    /** 事件入口：收录、删除、全量就绪、复位统一在此分派到私有迁移，外部不直接改内部书签表，保证去重合并口径收口一处。 */
    fun dispatch(event: BookmarkEvent): BookmarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookmarkEvent.DataReady -> onDataReady(event.list, event.thresholdMs)
            is BookmarkEvent.Add -> onAdd(event.bookmark)
            is BookmarkEvent.Remove -> onRemove(event.id)
            BookmarkEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(list: List<AudioBookmark>, threshold: Long): BookmarkState {
        if (threshold < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BookmarkMark.INVALID
            lastHint = "negative-threshold"
            stage = BookmarkStage.Failed
            reason = "merge threshold must be non-negative"
            return state
        }
        marks.clear()
        thresholdMs = threshold
        list.forEach { entry ->
            if (isValid(entry)) {
                ingest(entry)
            } else {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
            }
        }
        refreshState()
        refreshStage()
        return state
    }

    private fun onAdd(mark: AudioBookmark): BookmarkState {
        if (!isValid(mark)) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BookmarkMark.INVALID
            lastHint = "invalid-bookmark"
            stage = BookmarkStage.Failed
            reason = "bookmark fields out of range"
            return state
        }
        lastMark = ingest(mark)
        refreshState()
        refreshStage()
        return state
    }

    private fun onRemove(id: String): BookmarkState {
        val index = marks.indexOfFirst { it.id == id }
        if (index < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BookmarkMark.INVALID
            lastHint = "missing-id"
            refreshState()
            return state
        }
        marks.removeAt(index)
        lastMark = BookmarkMark.PLAIN
        lastHint = null
        refreshState()
        refreshStage()
        return state
    }

    private fun onReset(): BookmarkState {
        marks.clear()
        thresholdMs = 0L
        stage = BookmarkStage.Empty
        reason = null
        lastMark = BookmarkMark.PLAIN
        lastHint = null
        refreshState()
        return state
    }

    /** 收录：先双键去重，再临近合并；返回处置标记。 */
    private fun ingest(mark: AudioBookmark): BookmarkMark {
        val dupIndex = marks.indexOfFirst {
            it.chapterId == mark.chapterId && it.positionMs == mark.positionMs
        }
        if (dupIndex >= 0) {
            val old = marks[dupIndex]
            stats = stats.copy(duplicateCount = stats.duplicateCount + 1)
            if (mark.createdAtMs < old.createdAtMs) {
                marks[dupIndex] = mark
            }
            return BookmarkMark.DUPLICATE
        }
        if (thresholdMs > 0L) {
            val nearIndex = marks.indexOfFirst {
                it.chapterId == mark.chapterId && positionDiff(it.positionMs, mark.positionMs) < thresholdMs
            }
            if (nearIndex >= 0) {
                val old = marks[nearIndex]
                stats = stats.copy(mergedCount = stats.mergedCount + 1)
                // 只留更早的：位置靠前；平手时收录时刻早者留。
                if (mark.positionMs < old.positionMs ||
                    (mark.positionMs == old.positionMs && mark.createdAtMs < old.createdAtMs)
                ) {
                    marks[nearIndex] = mark
                }
                return BookmarkMark.MERGED
            }
        }
        marks.add(mark)
        return BookmarkMark.PLAIN
    }

    private fun positionDiff(a: Long, b: Long): Long = if (a >= b) a - b else b - a

    private fun isValid(mark: AudioBookmark): Boolean =
        mark.id.isNotBlank() && mark.chapterId.isNotBlank() &&
            mark.positionMs >= 0L && mark.createdAtMs >= 0L

    private fun refreshState() {
        val sorted = marks.sortedWith(
            compareBy({ it.chapterId }, { it.positionMs }, { it.createdAtMs }),
        )
        state = BookmarkState(sorted, thresholdMs)
        stats = stats.copy(survivorsCount = marks.size)
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == BookmarkStage.Failed) return
        stage = when {
            marks.isEmpty() -> BookmarkStage.Empty
            stats.duplicateCount > 0 || stats.mergedCount > 0 -> BookmarkStage.Degraded
            else -> BookmarkStage.Ready
        }
    }
}
