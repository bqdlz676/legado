package io.legado.app.core.host.toccurrent

import io.legado.app.core.host.toccurrent.ChapterRef
import io.legado.app.core.host.toccurrent.CurrentEvent
import io.legado.app.core.host.toccurrent.CurrentMark
import io.legado.app.core.host.toccurrent.CurrentStage
import io.legado.app.core.host.toccurrent.CurrentState
import io.legado.app.core.host.toccurrent.TocCurrentStats

/**
 * 当前章定位状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §3 判据）：
 * - ReadPosition 的 chapterIndex 越界钳到边界并记 CLAMPED；offsetRatio 钳到 [0,1]；
 * - currentId 取对应章节；scrollTarget 为全量列表下标（与折叠无关，不算可见下标）；
 * - 章节 id 重复只保留首条，计 deduped；
 * - 卷序号由调用方给的分卷边界推算：章节 index 落在哪一段；边界缺失则整本算一卷；
 * - Select 不存在的 id 不动作，记 INVALID；
 * - 四态：Ready / Degraded（章节缺失或 id 重复）/ Empty（零章节）/ Failed。
 */
class TocCurrentHost {

    /** 当前定位快照（不可变，外部只读）。 */
    var state: CurrentState = CurrentState(null, null, 0)
        private set

    /** 宿主显式状态。 */
    var stage: CurrentStage = CurrentStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CurrentMark = CurrentMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocCurrentStats = TocCurrentStats.Empty
        private set

    /** 去重后的全量章节，下标即全量下标。 */
    private var chapters: List<ChapterRef> = emptyList()

    /** 分卷边界章节下标（升序去重）；空表表示整本一卷。 */
    private var boundaries: List<Int> = emptyList()

    private var currentId: String? = null
    private var scrollTarget: Int? = null
    private var volumeIndex: Int = 0

    /** 事件入口。 */
    fun dispatch(event: CurrentEvent): CurrentState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CurrentEvent.SetChapters -> onSetChapters(event.chapters, event.volumeBoundaries)
            is CurrentEvent.ReadPosition -> onReadPosition(event.chapterIndex, event.offsetRatio)
            is CurrentEvent.Select -> onSelect(event.id)
            is CurrentEvent.DataMissing -> onDataMissing(event.reason)
        }
        return state
    }

    private fun onSetChapters(raw: List<ChapterRef>, bounds: List<Int>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<ChapterRef>()
        var deduped = 0
        for (ch in raw) {
            if (!seen.add(ch.id)) {
                deduped += 1
                continue
            }
            kept.add(ch)
        }
        chapters = kept.mapIndexed { index, ch -> ch.copy(index = index) }
        boundaries = bounds.filter { it >= 0 }.distinct().sorted()
        currentId = null
        scrollTarget = null
        volumeIndex = 0
        val degraded = deduped > 0
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            chapters.isEmpty() -> {
                stage = CurrentStage.Empty
                lastMark = CurrentMark.PLAIN
            }
            degraded -> {
                stage = CurrentStage.Degraded
                lastMark = CurrentMark.DEGRADED
            }
            else -> {
                stage = CurrentStage.Ready
                lastMark = CurrentMark.PLAIN
            }
        }
        reason = null
        publish()
    }

    private fun onReadPosition(chapterIndex: Int, offsetRatio: Double) {
        if (chapters.isEmpty()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CurrentMark.INVALID
            reason = null
            return
        }
        val last = chapters.size - 1
        var index = chapterIndex
        var indexClamped = false
        if (index < 0) {
            index = 0
            indexClamped = true
        }
        if (index > last) {
            index = last
            indexClamped = true
        }
        var ratio = offsetRatio
        var ratioClamped = false
        if (ratio < 0.0) {
            ratio = 0.0
            ratioClamped = true
        }
        if (ratio > 1.0) {
            ratio = 1.0
            ratioClamped = true
        }
        val chapter = chapters[index]
        currentId = chapter.id
        scrollTarget = index
        volumeIndex = volumeOf(index)
        val wasClamped = indexClamped || ratioClamped
        if (wasClamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (wasClamped) CurrentMark.CLAMPED else CurrentMark.PLAIN
        // 下标越界意味着章节记录缺失：定位降级。
        if (indexClamped) {
            stage = CurrentStage.Degraded
        }
        reason = null
        publish()
    }

    private fun onSelect(id: String) {
        val chapter = chapters.firstOrNull { it.id == id }
        if (chapter == null) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CurrentMark.INVALID
            reason = null
            return
        }
        currentId = chapter.id
        scrollTarget = chapter.index
        volumeIndex = volumeOf(chapter.index)
        lastMark = CurrentMark.PLAIN
        reason = null
        publish()
    }

    private fun onDataMissing(reason: String) {
        chapters = emptyList()
        boundaries = emptyList()
        currentId = null
        scrollTarget = null
        volumeIndex = 0
        stage = CurrentStage.Failed
        this.reason = reason
        lastMark = CurrentMark.INVALID
        publish()
    }

    /** 卷序号：边界下标 ≤ 当前下标的边界个数；无边界时恒为 0。 */
    private fun volumeOf(index: Int): Int = boundaries.count { it <= index }

    private fun publish() {
        state = CurrentState(
            currentId = currentId,
            scrollTarget = scrollTarget,
            volumeIndex = volumeIndex,
        )
    }
}
