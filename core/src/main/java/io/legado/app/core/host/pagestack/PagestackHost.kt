package io.legado.app.core.host.pagestack

import io.legado.app.core.host.pagestack.PagestackEvent
import io.legado.app.core.host.pagestack.PagestackMark
import io.legado.app.core.host.pagestack.PagestackStage
import io.legado.app.core.host.pagestack.PagestackState
import io.legado.app.core.host.pagestack.PagestackStats
import io.legado.app.core.host.pagestack.StackPage

/**
 * 页堆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，栈位归并与兜底挤出
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 同 slot 重复保留后到者（后开覆盖），计 overwrite。
 * - ② title 空白用「未命名页」兜底，计 filled。
 * - ③ 栈上限 6 页，超出时最老的被挤出，计 evicted。
 * - ④ depth 钳到 [0, 6]，越界计 clamped。
 * - ⑤ Pop 在空栈时被拒，计 rejected。
 * - ⑥ 四态 Ready / Degraded（有 overwrite / filled / evicted）/ Empty（无页）/ Failed。
 */
class PagestackHost {

    private companion object {
        /** 栈内页数上限（判据③）。 */
        const val MAX_PAGES = 6

        /** 纵深下限（判据④）。 */
        const val DEPTH_MIN = 0

        /** 纵深上限（判据④）。 */
        const val DEPTH_MAX = 6

        /** 空白标题兜底文案（判据②）。 */
        const val FALLBACK_TITLE = "未命名页"
    }

    /** 当前页堆快照（不可变，外部只读）。 */
    var state: PagestackState = PagestackState(pages = emptyList(), depth = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PagestackStage = PagestackStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PagestackMark = PagestackMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PagestackStats = PagestackStats.Empty
        private set

    /** 当前栈内页序列（按打开顺序，头部最老）。 */
    private var pages: List<StackPage> = emptyList()

    /** 当前栈纵深。 */
    private var depth: Int = 0

    /** 降级置位：发生过 overwrite / filled / evicted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PagestackEvent): PagestackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PagestackEvent.DataReady -> onDataReady(event.pages)
            is PagestackEvent.Push -> onPush(event.title)
            is PagestackEvent.Pop -> onPop()
            is PagestackEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawPages: List<StackPage>): PagestackState {
        if (stage == PagestackStage.Failed) {
            return reject()
        }

        var overwrite = 0
        var filled = 0
        val bySlot = LinkedHashMap<Int, StackPage>()
        for (raw in rawPages) {
            val title = if (raw.title.isBlank()) {
                filled += 1
                FALLBACK_TITLE
            } else {
                raw.title
            }
            val normalized = StackPage(slot = raw.slot, title = title)
            if (bySlot.containsKey(raw.slot)) {
                overwrite += 1
            }
            bySlot[raw.slot] = normalized
        }

        val loaded = bySlot.values.toMutableList()
        var evicted = 0
        while (loaded.size > MAX_PAGES) {
            loaded.removeAt(0)
            evicted += 1
        }
        pages = loaded

        val rawDepth = rawPages.size
        val depthClamped = rawDepth < DEPTH_MIN || rawDepth > DEPTH_MAX
        depth = rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX)

        if (overwrite > 0) {
            degraded = true
            stats = stats.copy(overwriteCount = stats.overwriteCount + overwrite)
        }
        if (filled > 0) {
            degraded = true
            stats = stats.copy(filledCount = stats.filledCount + filled)
        }
        if (evicted > 0) {
            degraded = true
            stats = stats.copy(evictedCount = stats.evictedCount + evicted)
        }
        if (depthClamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            evicted > 0 -> PagestackMark.EVICTED
            overwrite > 0 -> PagestackMark.OVERWRITE
            filled > 0 -> PagestackMark.FILLED
            depthClamped -> PagestackMark.CLAMPED
            else -> PagestackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onPush(rawTitle: String): PagestackState {
        if (stage == PagestackStage.Failed) {
            return reject()
        }

        val filled = rawTitle.isBlank()
        val title = if (filled) FALLBACK_TITLE else rawTitle
        val nextSlot = pages.size
        val page = StackPage(slot = nextSlot, title = title)

        val next = pages.toMutableList()
        next.add(page)

        var evicted = 0
        while (next.size > MAX_PAGES) {
            next.removeAt(0)
            evicted += 1
        }
        pages = next

        val rawDepth = depth + 1
        val depthClamped = rawDepth < DEPTH_MIN || rawDepth > DEPTH_MAX
        depth = rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX)

        if (filled) {
            degraded = true
            stats = stats.copy(filledCount = stats.filledCount + 1)
        }
        if (evicted > 0) {
            degraded = true
            stats = stats.copy(evictedCount = stats.evictedCount + evicted)
        }
        if (depthClamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            evicted > 0 -> PagestackMark.EVICTED
            filled -> PagestackMark.FILLED
            depthClamped -> PagestackMark.CLAMPED
            else -> PagestackMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onPop(): PagestackState {
        if (stage == PagestackStage.Failed) {
            return reject()
        }
        if (pages.isEmpty()) {
            return reject()
        }

        val next = pages.toMutableList()
        next.removeAt(next.size - 1)
        pages = next

        val rawDepth = depth - 1
        val depthClamped = rawDepth < DEPTH_MIN || rawDepth > DEPTH_MAX
        depth = rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX)
        if (depthClamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (depthClamped) PagestackMark.CLAMPED else PagestackMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PagestackState {
        pages = emptyList()
        depth = 0
        degraded = false
        stage = PagestackStage.Empty
        reason = null
        lastMark = PagestackMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == PagestackStage.Failed) {
            return
        }
        stage = when {
            pages.isEmpty() -> PagestackStage.Empty
            degraded -> PagestackStage.Degraded
            else -> PagestackStage.Ready
        }
    }

    private fun reject(): PagestackState {
        lastMark = PagestackMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PagestackState {
        state = PagestackState(pages = pages, depth = depth)
        return state
    }
}
