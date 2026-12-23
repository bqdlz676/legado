package io.legado.app.core.host.tabblank2

/**
 * D25 导航空态与非法态迁移器（纯 JVM 纯整数，可单测；不读系统钟、不做 IO、无协程）。
 *
 * 判定口径（优先级自上而下）：
 * - count 为负、count 超过 3、或落点序号越界（有 Tab 时 current ∉ [0, count)）落 Failed（INVALID）；
 * - count 为零落 Empty（NONE）：无 Tab 文案键与建议键；
 * - count 为 1–2 落 Empty（MISSING）：缺 Tab 文案键与建议键；
 * - count 为 3 判齐备；首次启动未落书架落 Degraded（FIRST_LAUNCH_MISMATCH），其余落 Ready；
 * - 首次启动默认落书架：defaultShelf = firstLaunch，与当前落点无关；
 * - nowMs 仅事件透传，Host 自身不取系统时钟。
 */
class Tabblank2Host {

    private companion object {
        const val FIXED_COUNT = 3
        const val SHELF_TAB = 0
    }

    /** 当前归因结论快照（不可变，外部只读）。 */
    var state: Tabblank2Resolution = Tabblank2Resolution(
        count = 0,
        current = 0,
        firstLaunch = false,
        tabsReady = false,
        defaultShelf = false,
        copyKey = "",
        adviceKey = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Tabblank2Stage = Tabblank2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Tabblank2Mark = Tabblank2Mark.INVALID
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Tabblank2Stats = Tabblank2Stats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Tabblank2Event): Tabblank2Resolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Tabblank2Event.Inspect -> onInspect(event)
            Tabblank2Event.Reset -> onReset()
        }
    }

    private fun onInspect(e: Tabblank2Event.Inspect): Tabblank2Resolution {
        if (stage is Tabblank2Stage.Failed) {
            reject()
            return state
        }
        if (e.count < 0) {
            fail("Tab 数为负：count=${e.count}")
            return state
        }
        if (e.count > FIXED_COUNT) {
            fail("Tab 数超出三 Tab 裁剪：count=${e.count}")
            return state
        }
        if (e.count > 0 && (e.current < 0 || e.current >= e.count)) {
            fail("落点序号越界：current=${e.current}, count=${e.count}")
            return state
        }
        return when {
            e.count == 0 -> onNone(e)
            e.count < FIXED_COUNT -> onMissing(e)
            else -> onReadySet(e)
        }
    }

    private fun onNone(e: Tabblank2Event.Inspect): Tabblank2Resolution {
        val decision = Tabblank2Resolution(
            count = e.count,
            current = e.current,
            firstLaunch = e.firstLaunch,
            tabsReady = false,
            defaultShelf = e.firstLaunch,
            copyKey = "tab.blank2.none",
            adviceKey = "tab.blank2.none.hint",
        )
        state = decision
        stage = Tabblank2Stage.Empty
        lastMark = Tabblank2Mark.NONE
        reason = ""
        stats = stats.copy(noneCount = stats.noneCount + 1)
        return decision
    }

    private fun onMissing(e: Tabblank2Event.Inspect): Tabblank2Resolution {
        val decision = Tabblank2Resolution(
            count = e.count,
            current = e.current,
            firstLaunch = e.firstLaunch,
            tabsReady = false,
            defaultShelf = e.firstLaunch,
            copyKey = "tab.blank2.missing",
            adviceKey = "tab.blank2.missing.hint",
        )
        state = decision
        stage = Tabblank2Stage.Empty
        lastMark = Tabblank2Mark.MISSING
        reason = ""
        stats = stats.copy(missingCount = stats.missingCount + 1)
        return decision
    }

    private fun onReadySet(e: Tabblank2Event.Inspect): Tabblank2Resolution {
        val mismatch = e.firstLaunch && e.current != SHELF_TAB
        val decision = Tabblank2Resolution(
            count = e.count,
            current = e.current,
            firstLaunch = e.firstLaunch,
            tabsReady = true,
            defaultShelf = e.firstLaunch,
            copyKey = if (mismatch) "tab.blank2.firstlaunch.mismatch" else "",
            adviceKey = if (mismatch) "tab.blank2.firstlaunch.hint" else "",
        )
        state = decision
        reason = ""
        if (mismatch) {
            stage = Tabblank2Stage.Degraded
            lastMark = Tabblank2Mark.FIRST_LAUNCH_MISMATCH
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        } else {
            stage = Tabblank2Stage.Ready
            lastMark = Tabblank2Mark.READY
            stats = stats.copy(readyCount = stats.readyCount + 1)
        }
        return decision
    }

    private fun onReset(): Tabblank2Resolution {
        state = Tabblank2Resolution(
            count = 0,
            current = 0,
            firstLaunch = false,
            tabsReady = false,
            defaultShelf = false,
            copyKey = "",
            adviceKey = "",
        )
        stage = Tabblank2Stage.Empty
        reason = ""
        lastMark = Tabblank2Mark.INVALID
        return state
    }

    private fun reject() {
        lastMark = Tabblank2Mark.INVALID
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = Tabblank2Stage.Failed
        lastMark = Tabblank2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
