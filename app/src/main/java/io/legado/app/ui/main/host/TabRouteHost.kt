package io.legado.app.ui.main.host

/**
 * FU-252 三 Tab 路由（乙-6 发现页与导航，挂载 D25）。
 *
 * 〔三 Tab〕[Tab.Read] 阅读 / [Tab.Discover] 发现 / [Tab.Shelf] 书架。
 * 〔可恢复〕路由状态可随进程重建恢复：[TabRouteSnapshot] 为纯数据快照，
 * 装配层落 `savedInstanceState`；重建后 [TabRouteStore.restore] 回到原 Tab 与原滚动位置。
 *
 * 〔三态落点〕
 *  - 无数据：初始未发起导航记录；
 *  - 加载：恢复快照进行中（[Restore] 经 [TabRouteAction.BeginRestore] 入口）；
 *  - 失败：快照非法（未知 Tab 键）→ 登记原因，回退阅读 Tab，不崩、不空白。
 *
 * 〔边界〕Host 不持 View、不 startActivity；切换结论只写状态，跳转归装配层。
 */

/** 底部三 Tab 封闭集合。 */
sealed interface Tab {

    /** 阅读 Tab。 */
    data object Read : Tab

    /** 发现 Tab。 */
    data object Discover : Tab

    /** 书架 Tab。 */
    data object Shelf : Tab

    companion object {
        /** 按键还原 Tab；未知键返回 null（由 Store 落失败态）。 */
        fun fromKey(key: String): Tab? = when (key) {
            "read" -> Read
            "discover" -> Discover
            "shelf" -> Shelf
            else -> null
        }

        /** Tab 稳定键，进快照 / 持久化用。 */
        fun keyOf(tab: Tab): String = when (tab) {
            Read -> "read"
            Discover -> "discover"
            Shelf -> "shelf"
        }
    }
}

/**
 * 路由恢复快照（可序列化纯数据，装配层落 savedInstanceState）。
 *
 * @param currentTabKey 当前 Tab 键（[Tab.keyOf]）。
 * @param scrollPositions 各 Tab 滚动位置（下标 px），键为 Tab 键。
 */
data class TabRouteSnapshot(
    val currentTabKey: String,
    val scrollPositions: Map<String, Int>,
)

/**
 * 路由不可变快照。
 *
 * @param current 当前 Tab。
 * @param scrollPositions 各 Tab 已存滚动位置。
 * @param restored 是否已从快照恢复。
 * @param error 失败原因；非失败态为 null。
 */
data class TabRouteState(
    val current: Tab,
    val scrollPositions: Map<String, Int>,
    val restored: Boolean,
    val error: String?,
)

/** 路由事件封闭集合。 */
sealed interface TabRouteAction {

    /** 切换到目标 Tab。 */
    data class Switch(val tab: Tab) : TabRouteAction

    /** 登记某 Tab 最新滚动位置。 */
    data class SaveScroll(val tab: Tab, val position: Int) : TabRouteAction

    /** 开始从快照恢复（加载态落点）。 */
    data object BeginRestore : TabRouteAction

    /** 用快照恢复路由；非法键落失败态并回退。 */
    data class Restore(val snapshot: TabRouteSnapshot) : TabRouteAction

    /** 清除失败原因。 */
    data object ClearError : TabRouteAction
}

/**
 * 路由状态持有与恢复收口。
 *
 * 纪律：不持 View、不 startActivity；快照进出经纯数据 [TabRouteSnapshot]，
 * 恢复结论可回读断言（原 Tab + 原滚动位置）。
 */
class TabRouteStore {
    private var current: Tab = Tab.Read
    private val scrollPositions: MutableMap<String, Int> = mutableMapOf()
    private var restored: Boolean = false
    private var restoring: Boolean = false
    private var error: String? = null

    /** 当前不可变快照。 */
    val state: TabRouteState
        get() = TabRouteState(
            current = current,
            scrollPositions = scrollPositions.toMap(),
            restored = restored,
            error = error,
        )

    /** 事件收口。 */
    fun dispatch(action: TabRouteAction) {
        when (action) {
            is TabRouteAction.Switch -> {
                current = action.tab
                error = null
            }
            is TabRouteAction.SaveScroll -> {
                scrollPositions[Tab.keyOf(action.tab)] = action.position.coerceAtLeast(0)
            }
            TabRouteAction.BeginRestore -> {
                restoring = true
                error = null
            }
            is TabRouteAction.Restore -> restore(action.snapshot)
            TabRouteAction.ClearError -> error = null
        }
    }

    /** 导出当前路由快照（进程重建前由装配层保存）。 */
    fun snapshot(): TabRouteSnapshot =
        TabRouteSnapshot(
            currentTabKey = Tab.keyOf(current),
            scrollPositions = scrollPositions.toMap(),
        )

    /**
     * 从快照恢复：回原 Tab + 原滚动位置。
     * 快照 Tab 键非法 → 落失败态、原因登记，当前 Tab 回退 [Tab.Read]，不抛穿透。
     */
    fun restore(snapshot: TabRouteSnapshot) {
        restoring = false
        val tab = Tab.fromKey(snapshot.currentTabKey)
        if (tab == null) {
            error = "路由快照非法：未知 Tab 键 ${snapshot.currentTabKey}"
            current = Tab.Read
            restored = false
            return
        }
        current = tab
        scrollPositions.clear()
        scrollPositions += snapshot.scrollPositions
        restored = true
        error = null
    }

    /** 取某 Tab 已存滚动位置；未登记为 0。 */
    fun positionOf(tab: Tab): Int =
        scrollPositions[Tab.keyOf(tab)] ?: 0

    /** 当前 Tab。 */
    fun currentTab(): Tab = current

    /** 是否已完成恢复。 */
    fun isRestored(): Boolean = restored

    /** 三态落点：无数据（尚未产生任何导航记录）。 */
    fun isEmpty(): Boolean = !restored && scrollPositions.isEmpty() && error == null

    /** 三态落点：恢复加载中。 */
    fun isRestoring(): Boolean = restoring

    /** 三态落点：失败（快照非法等）。 */
    fun isFailed(): Boolean = error != null

    /** 最近失败原因。 */
    fun currentError(): String? = error
}
