package io.legado.app.ui.main.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.main.host.Tab
import io.legado.app.ui.main.host.TabRouteSnapshot
import io.legado.app.ui.main.host.TabRouteState

/**
 * FU-252 三 Tab 路由壳视觉层（乙-6 发现页与导航，挂载 D25）。
 *
 * 〔三 Tab〕[Tab.Read] 阅读 / [Tab.Discover] 发现 / [Tab.Shelf] 书架。
 * 〔可恢复〕进程重建后回原 Tab + 原滚动位置；快照由 host 侧 `TabRouteStore` 收口，
 * 本件只读 [TabRouteState]，不持 View、不 startActivity、不自行持久化。
 *
 * 〔三态落点〕
 *  - 无数据：尚未产生导航记录（初始阅读 Tab，位置全 0）；
 *  - 加载：恢复快照进行中；
 *  - 失败：快照非法 → 回退阅读 Tab，失败原因经方案透出，不崩、不空白。
 */

/** FU-252 三 Tab 路由视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object TabRouteVisualPlan {

    /** 三 Tab 排布顺序（即底栏顺序）。 */
    val TAB_ORDER: List<Tab> = listOf(Tab.Read, Tab.Discover, Tab.Shelf)

    /** 失败兜底 Tab（非法快照回退口）。 */
    val FALLBACK_TAB: Tab = Tab.Read

    /** 单 Tab 入口视图模型（不可变）。 */
    data class TabEntry(
        val tab: Tab,
        val label: String,
        val active: Boolean,
        val scrollPosition: Int,
    )

    /** 路由排布决策（不可变）。 */
    data class TabRoutePlan(
        val entries: List<TabEntry>,
        val active: Tab,
        val restored: Boolean,
        val restoring: Boolean,
        val failed: Boolean,
        val errorMessage: String?,
        val snapshot: TabRouteSnapshot,
    )

    /**
     * 由 host 不可变快照推导三 Tab 排布；滚动位置缺省回 0。
     *
     * @param restoring 恢复进行中标记（host 收口 BeginRestore 期间喂入）；快照本身不持该位。
     */
    fun plan(state: TabRouteState, restoring: Boolean = false): TabRoutePlan {
        val entries = TAB_ORDER.map { tab -> entryFor(state, tab) }
        return TabRoutePlan(
            entries = entries,
            active = state.current,
            restored = state.restored,
            restoring = restoring,
            failed = state.error != null,
            errorMessage = state.error,
            snapshot = snapshotOf(state),
        )
    }

    /** 取某一 Tab 入口视图模型。 */
    fun entryFor(state: TabRouteState, tab: Tab): TabEntry =
        TabEntry(
            tab = tab,
            label = label(tab),
            active = state.current == tab,
            scrollPosition = positionOf(state, tab),
        )

    /** 某 Tab 已存滚动位置；未登记为 0。 */
    fun positionOf(state: TabRouteState, tab: Tab): Int =
        state.scrollPositions[Tab.keyOf(tab)] ?: 0

    /** 当前是否命中某 Tab。 */
    fun isActive(state: TabRouteState, tab: Tab): Boolean = state.current == tab

    /** 导出可恢复快照（装配层落 savedInstanceState）。 */
    fun snapshotOf(state: TabRouteState): TabRouteSnapshot =
        TabRouteSnapshot(
            currentTabKey = Tab.keyOf(state.current),
            scrollPositions = state.scrollPositions.toMap(),
        )

    /** Tab 首屏中文标签。 */
    fun label(tab: Tab): String = when (tab) {
        Tab.Read -> "阅读"
        Tab.Discover -> "发现"
        Tab.Shelf -> "书架"
    }
}

/**
 * FU-252 三 Tab 路由壳 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onSwitch 切换 Tab 意图回调；跳转归装配层，视觉层不做路由。
 */
@Composable
fun TabRouteView(
    state: TabRouteState,
    modifier: Modifier = Modifier,
    onSwitch: (Tab) -> Unit = {},
) {
    val plan = TabRouteVisualPlan.plan(state)
    Row(modifier = modifier.fillMaxWidth()) {
        plan.entries.forEach { entry ->
            Row(
                modifier = Modifier
                    .clickable { onSwitch(entry.tab) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                BasicText(text = entry.label + if (entry.active) " ·" else "")
            }
        }
    }
    plan.errorMessage?.let { message ->
        BasicText(
            text = message,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
