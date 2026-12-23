package io.legado.app.core.host.tabsearch

/**
 * D25 搜索浮层迁移器（纯 JVM 纯整数，可单测；不读系统钟、不做 IO、无协程、无浮点）。
 *
 * 判定口径：
 * - Tab 序号越界、搜索框高度为负、可视高为负，落 Failed（INVALID），不夹紧；
 * - 可视高为零落 Empty：无视图承载浮层，高度与占满均为零值；
 * - 仅书架 Tab（序号 0）可展开；发现 / 设置 Tab 一律不挂搜索入口；
 * - 书架浮层：收起时高 = 搜索框高，展开时高 = 可视高；框高超过可视高按 Degraded 裁到可视高；
 * - 占满判据：overlayHeight × 3 > visibleHeight × 2（严格大于 2/3，先判可视高非零）；
 * - nowMs 仅事件透传，Host 自身不取系统时钟。
 */
class TabsearchHost {

    private companion object {
        const val SHELF_TAB = 0
        const val TAB_COUNT = 3
    }

    /** 当前浮层结论快照（不可变，外部只读）。 */
    var state: TabsearchDecision = TabsearchDecision(
        current = 0,
        expanded = false,
        boxHeight = 0,
        visibleHeight = 0,
        canExpand = false,
        overlayHeight = 0,
        full = false,
        copyKey = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TabsearchStage = TabsearchStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TabsearchMark = TabsearchMark.INVALID
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TabsearchStats = TabsearchStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TabsearchEvent): TabsearchDecision {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TabsearchEvent.Inspect -> onInspect(event)
            TabsearchEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: TabsearchEvent.Inspect): TabsearchDecision {
        if (stage is TabsearchStage.Failed) {
            reject()
            return state
        }
        if (e.current < 0 || e.current >= TAB_COUNT) {
            fail("Tab 序号越界：current=${e.current}")
            return state
        }
        if (e.boxHeight < 0) {
            fail("搜索框高度为负：boxHeight=${e.boxHeight}")
            return state
        }
        if (e.visibleHeight < 0) {
            fail("可视高为负：visibleHeight=${e.visibleHeight}")
            return state
        }
        if (e.visibleHeight == 0) {
            val decision = TabsearchDecision(
                current = e.current,
                expanded = e.expanded,
                boxHeight = e.boxHeight,
                visibleHeight = e.visibleHeight,
                canExpand = false,
                overlayHeight = 0,
                full = false,
                copyKey = "tab.search.empty",
            )
            state = decision
            stage = TabsearchStage.Empty
            lastMark = TabsearchMark.EMPTY_VIEWPORT
            reason = ""
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return decision
        }
        if (e.current != SHELF_TAB) {
            val decision = TabsearchDecision(
                current = e.current,
                expanded = e.expanded,
                boxHeight = e.boxHeight,
                visibleHeight = e.visibleHeight,
                canExpand = false,
                overlayHeight = 0,
                full = false,
                copyKey = "tab.search.unsupported",
            )
            state = decision
            stage = TabsearchStage.Ready
            lastMark = TabsearchMark.OTHER_TAB
            reason = ""
            stats = stats.copy(otherTabCount = stats.otherTabCount + 1)
            return decision
        }
        return onShelf(e)
    }

    private fun onShelf(e: TabsearchEvent.Inspect): TabsearchDecision {
        val tall = e.boxHeight > e.visibleHeight
        val overlayHeight = when {
            tall -> e.visibleHeight
            e.expanded -> e.visibleHeight
            else -> e.boxHeight
        }
        val full = overlayHeight * 3 > e.visibleHeight * 2
        val mark = when {
            tall -> TabsearchMark.BOX_TALL
            e.expanded -> TabsearchMark.SHELF_EXPANDED
            else -> TabsearchMark.SHELF_COLLAPSED
        }
        val copyKey = if (e.expanded) "tab.search.expanded" else "tab.search.collapsed"
        val decision = TabsearchDecision(
            current = e.current,
            expanded = e.expanded,
            boxHeight = e.boxHeight,
            visibleHeight = e.visibleHeight,
            canExpand = true,
            overlayHeight = overlayHeight,
            full = full,
            copyKey = copyKey,
        )
        state = decision
        lastMark = mark
        reason = ""
        stats = stats.copy(shelfCount = stats.shelfCount + 1)
        if (e.expanded) {
            stats = stats.copy(expandedCount = stats.expandedCount + 1)
        }
        stage = if (tall) TabsearchStage.Degraded else TabsearchStage.Ready
        if (tall) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        }
        return decision
    }

    private fun onReset(): TabsearchDecision {
        state = TabsearchDecision(
            current = 0,
            expanded = false,
            boxHeight = 0,
            visibleHeight = 0,
            canExpand = false,
            overlayHeight = 0,
            full = false,
            copyKey = "",
        )
        stage = TabsearchStage.Empty
        reason = ""
        lastMark = TabsearchMark.INVALID
        return state
    }

    private fun reject() {
        lastMark = TabsearchMark.INVALID
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = TabsearchStage.Failed
        lastMark = TabsearchMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
