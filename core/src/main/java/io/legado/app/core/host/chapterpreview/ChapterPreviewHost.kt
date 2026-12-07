package io.legado.app.core.host.chapterpreview

import io.legado.app.core.host.chapterpreview.ChapterPreviewEvent
import io.legado.app.core.host.chapterpreview.ChapterPreviewMark
import io.legado.app.core.host.chapterpreview.ChapterPreviewStage
import io.legado.app.core.host.chapterpreview.ChapterPreviewStats
import io.legado.app.core.host.chapterpreview.FALLBACK_SNIPPET
import io.legado.app.core.host.chapterpreview.FALLBACK_TITLE
import io.legado.app.core.host.chapterpreview.PreviewEntry
import io.legado.app.core.host.chapterpreview.PreviewState

/**
 * 章节预览状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 条目按 index 升序稳定排序，重复 index 保留先到者，计 deduped（判据①）；
 * - [Select] 越界被拒，计 rejected（判据②）；
 * - [Next] 在末尾不动、[Prev] 在头部不动，计 noop（判据③）；
 * - title / snippet 空白兜底填充且不丢条，计 filled（判据④）；
 * - currentIndex 初始为首条 index，空表为 -1（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 *
 * 边界兜底：空表上 [Next] / [Prev] 驳回；`Reset` 回到初始快照，累计统计不清零；
 * 本包事件集合内无独立失败入口，Failed 分支为契约对称预留。
 */
class ChapterPreviewHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: PreviewState = PreviewState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ChapterPreviewStage = ChapterPreviewStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChapterPreviewMark = ChapterPreviewMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapterPreviewStats = ChapterPreviewStats.Empty
        private set

    private val entries: MutableList<PreviewEntry> = mutableListOf()
    private var currentIndex: Int = -1

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ChapterPreviewEvent): PreviewState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = ChapterPreviewMark.PLAIN
        return when (event) {
            is ChapterPreviewEvent.DataReady -> onDataReady(event.list)
            is ChapterPreviewEvent.Select -> onSelect(event.index)
            ChapterPreviewEvent.Next -> onNext()
            ChapterPreviewEvent.Prev -> onPrev()
            ChapterPreviewEvent.Reset -> onReset()
        }
    }

    /** 批量入账：空白兜底 → 重复 index 保留先到者 → 按 index 稳定升序。 */
    private fun onDataReady(list: List<PreviewEntry>): PreviewState {
        val kept = mutableListOf<PreviewEntry>()
        val seen = mutableSetOf<Int>()
        var deduped = 0
        var filled = 0
        for (raw in list) {
            var title = raw.title
            var snippet = raw.snippet
            var needed = false
            if (title.isBlank()) {
                title = FALLBACK_TITLE
                needed = true
            }
            if (snippet.isBlank()) {
                snippet = FALLBACK_SNIPPET
                needed = true
            }
            if (needed) {
                filled += 1
            }
            if (raw.index in seen) {
                deduped += 1
                continue
            }
            seen.add(raw.index)
            kept.add(PreviewEntry(index = raw.index, title = title, snippet = snippet))
        }
        kept.sortBy { it.index }
        entries.clear()
        entries.addAll(kept)
        currentIndex = entries.firstOrNull()?.index ?: -1
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            filledCount = stats.filledCount + filled,
        )
        lastMark = when {
            deduped > 0 -> ChapterPreviewMark.DEDUPED
            filled > 0 -> ChapterPreviewMark.FILLED
            else -> ChapterPreviewMark.PLAIN
        }
        if (deduped == 0 && filled == 0) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onSelect(index: Int): PreviewState {
        if (entries.isEmpty()) {
            reject()
            return snapshot()
        }
        val hit = entries.firstOrNull { it.index == index }
        if (hit == null) {
            reject()
            return snapshot()
        }
        currentIndex = hit.index
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onNext(): PreviewState {
        if (entries.isEmpty()) {
            reject()
            return snapshot()
        }
        val pos = entries.indexOfFirst { it.index == currentIndex }
        if (pos < 0 || pos == entries.size - 1) {
            noop()
            return snapshot()
        }
        currentIndex = entries[pos + 1].index
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onPrev(): PreviewState {
        if (entries.isEmpty()) {
            reject()
            return snapshot()
        }
        val pos = entries.indexOfFirst { it.index == currentIndex }
        if (pos <= 0) {
            noop()
            return snapshot()
        }
        currentIndex = entries[pos - 1].index
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): PreviewState {
        entries.clear()
        currentIndex = -1
        reason = null
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun reject() {
        lastMark = ChapterPreviewMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun noop() {
        lastMark = ChapterPreviewMark.NOOP
        stats = stats.copy(noopCount = stats.noopCount + 1)
    }

    private fun deriveStage(): ChapterPreviewStage {
        if (stage == ChapterPreviewStage.Failed) {
            return ChapterPreviewStage.Failed
        }
        if (entries.isEmpty()) {
            return ChapterPreviewStage.Empty
        }
        if (stats.dedupedCount > 0 || stats.filledCount > 0) {
            return ChapterPreviewStage.Degraded
        }
        return ChapterPreviewStage.Ready
    }

    private fun snapshot(): PreviewState {
        state = PreviewState(
            entries = entries.toList(),
            currentIndex = currentIndex,
        )
        return state
    }
}
