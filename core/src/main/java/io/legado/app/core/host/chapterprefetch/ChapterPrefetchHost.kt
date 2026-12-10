package io.legado.app.core.host.chapterprefetch

import io.legado.app.core.host.chapterprefetch.ChapterPrefetchStats
import io.legado.app.core.host.chapterprefetch.FAIL_LIMIT
import io.legado.app.core.host.chapterprefetch.MAX_INFLIGHT
import io.legado.app.core.host.chapterprefetch.PrefetchEvent
import io.legado.app.core.host.chapterprefetch.PrefetchMark
import io.legado.app.core.host.chapterprefetch.PrefetchStage
import io.legado.app.core.host.chapterprefetch.PrefetchState
import io.legado.app.core.host.chapterprefetch.WINDOW_NEXT
import io.legado.app.core.host.chapterprefetch.WINDOW_PREV

/**
 * 章节预取状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 窗口候选序固定为 center+1、center-1、center+2、center-2；越界章直接不排（判据①②）；
 * - 在飞满 [MAX_INFLIGHT] 时新任务留在队列，不派发（判据③）；
 * - 同一章连续失败 [FAIL_LIMIT] 次后进入永久跳过集，后续窗口重建也不再入队（判据④）；
 * - 已加载 / 已在队 / 在飞 / 已跳过的章不重复入队，计入去重（判据⑤）；
 * - 状态派生：有失败待重试为 Degraded；无待预取为 Empty；非法输入进 Failed（判据⑥）。
 *
 * 边界兜底：空态 / Failed 态下的翻页与回执一律拒绝不崩；Loaded 成功后清掉该章失败计数；
 * 已加载与已跳过集在切换中心时保留，避免同一章反复拉取。
 */
class ChapterPrefetchHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: PrefetchState = PrefetchState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PrefetchStage = PrefetchStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PrefetchMark = PrefetchMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapterPrefetchStats = ChapterPrefetchStats.Empty
        private set

    private var center: Int = -1
    private var chapterCount: Int = 0
    private val queued: MutableList<Int> = mutableListOf()
    private val loaded: MutableSet<Int> = mutableSetOf()
    private val inflight: MutableSet<Int> = mutableSetOf()
    private val skipped: MutableSet<Int> = mutableSetOf()
    private val failCount: MutableMap<Int, Int> = mutableMapOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PrefetchEvent): PrefetchState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = PrefetchMark.PLAIN
        return when (event) {
            is PrefetchEvent.SetCenter -> onSetCenter(event.index, event.chapterCount)
            PrefetchEvent.Next -> onNext()
            PrefetchEvent.Prev -> onPrev()
            is PrefetchEvent.Loaded -> onLoaded(event.index)
            is PrefetchEvent.Failed -> onFailed(event.index)
            PrefetchEvent.Reset -> onReset()
        }
    }

    private fun onSetCenter(index: Int, count: Int): PrefetchState {
        if (index < 0 || count <= 0) {
            stage = PrefetchStage.Failed
            reason = "设章非法：index=$index, chapterCount=$count"
            lastMark = PrefetchMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        center = index
        chapterCount = count
        queued.clear()
        inflight.clear()
        rebuildWindow()
        stage = deriveStage()
        reason = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onNext(): PrefetchState {
        if (center < 0 || stage == PrefetchStage.Failed) {
            lastMark = PrefetchMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        center = (center + 1).coerceAtMost(chapterCount - 1)
        queued.clear()
        inflight.clear()
        rebuildWindow()
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onPrev(): PrefetchState {
        if (center < 0 || stage == PrefetchStage.Failed) {
            lastMark = PrefetchMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        center = (center - 1).coerceAtLeast(0)
        queued.clear()
        inflight.clear()
        rebuildWindow()
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onLoaded(index: Int): PrefetchState {
        if (index !in inflight && index !in loaded) {
            lastMark = PrefetchMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        inflight.remove(index)
        loaded.add(index)
        failCount.remove(index)
        pump()
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onFailed(index: Int): PrefetchState {
        if (index !in inflight && index !in queued) {
            lastMark = PrefetchMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        inflight.remove(index)
        queued.remove(index)
        val consecutive = (failCount[index] ?: 0) + 1
        failCount[index] = consecutive
        if (consecutive >= FAIL_LIMIT) {
            skipped.add(index)
            queued.remove(index)
            failCount.remove(index)
            lastMark = PrefetchMark.SKIPPED
            stats = stats.copy(skippedCount = stats.skippedCount + 1)
        } else {
            if (index !in queued) {
                queued.add(index)
            }
            lastMark = PrefetchMark.DEDUP
        }
        pump()
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): PrefetchState {
        center = -1
        chapterCount = 0
        queued.clear()
        loaded.clear()
        inflight.clear()
        skipped.clear()
        failCount.clear()
        stage = PrefetchStage.Empty
        reason = null
        lastMark = PrefetchMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    /**
     * 按固定优先级序排布窗口：一跳（center±1）优先补在飞槽位，二跳（center±2）留队列；
     * 越界不排，已占用 / 已加载 / 已跳过计去重。
     */
    private fun rebuildWindow() {
        val oneHop = listOf(center + 1, center - 1)
        val twoHop = listOf(center + 2, center - 2)
        for (candidate in oneHop) {
            if (!acceptCandidate(candidate)) continue
            if (inflight.size < MAX_INFLIGHT) inflight.add(candidate) else queued.add(candidate)
        }
        for (candidate in twoHop) {
            if (!acceptCandidate(candidate)) continue
            if (inflight.size < MAX_INFLIGHT) inflight.add(candidate) else queued.add(candidate)
        }
        // 初始排布不补派二跳；在飞槽空缺只在 Loaded / Failed 后由 pump 从队首补。
    }

    /** 校验候选章是否可入窗；越界 / 已占用计去重并返回 false。 */
    private fun acceptCandidate(candidate: Int): Boolean {
        if (candidate < 0 || candidate >= chapterCount) return false
        if (candidate in loaded || candidate in inflight ||
            candidate in skipped || candidate in queued
        ) {
            stats = stats.copy(dedupedCount = stats.dedupedCount + 1)
            return false
        }
        return true
    }

    /** 在飞未满则从队首补派，直到满员或队列空。 */
    private fun pump() {
        while (inflight.size < MAX_INFLIGHT && queued.isNotEmpty()) {
            val next = queued.removeAt(0)
            inflight.add(next)
        }
    }

    private fun deriveStage(): PrefetchStage {
        if (failCount.isNotEmpty()) {
            return PrefetchStage.Degraded
        }
        if (queued.isEmpty() && inflight.isEmpty()) {
            return PrefetchStage.Empty
        }
        return PrefetchStage.Ready
    }

    private fun snapshot(): PrefetchState {
        state = PrefetchState(
            center = center,
            windowPrev = WINDOW_PREV,
            windowNext = WINDOW_NEXT,
            queued = queued.toList(),
            loaded = loaded.toSet(),
            inflight = inflight.size,
            failCount = failCount.toMap(),
        )
        return state
    }
}
