package io.legado.app.ui.map.view

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.MAP_SHELL_DEGRADED_MESSAGE
import io.legado.app.ui.map.host.MapShellState
import io.legado.app.ui.map.host.MapView

/**
 * FU-230 地图壳视觉层（乙-2 地图壳，挂载 D17；规格 §FU-230）。
 *
 * 三视图 [MapView.Planar2D] / [MapView.Globe3D] / [MapView.Sky] 共用**一个**宿主壳：
 * 切换只换落点槽位，不重建 Activity、不重建宿主；切走上一视图的 GPU 释放名单由
 * [MapShellVisualPlan.releaseRoster] 决策，申请 / 释放副作用登记在 host 侧 FU-503 互斥门。
 *
 * 三态落点：
 *  - 无数据（图层空、非加载、无错误）→ 空骨架；
 *  - 加载（busy）→ 加载骨架；
 *  - 失败（error 非空）→ 保留上一帧 + 降级静态帧角标。
 *
 * 本件只做渲染落点与标签决策；不持 View、不 startActivity、不触 Android 运行时。
 */

/** FU-230 地图壳视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object MapShellVisualPlan {

    /** 壳内三档视图排布顺序（即首屏切换顺序）。 */
    val TAB_ORDER: List<MapView> = listOf(MapView.Planar2D, MapView.Globe3D, MapView.Sky)

    /** 降级帧文案：沿用 host 侧冻结常量，不另立第二套文案。 */
    const val DEGRADED_MESSAGE: String = MAP_SHELL_DEGRADED_MESSAGE

    /** 渲染落点槽位。 */
    sealed interface ShellSlot {
        /** 就绪宿主：直接挂载当前视图宿主。 */
        data class Host(val view: MapView) : ShellSlot

        /** 无数据骨架：禁空白，先画空壳占位。 */
        data object EmptySkeleton : ShellSlot

        /** 加载骨架：装载中保持骨架占位。 */
        data object LoadingSkeleton : ShellSlot

        /** 失败降级帧：保留上一帧，叠加降级静态帧提示。 */
        data class DegradedFrame(val message: String) : ShellSlot
    }

    /** 由 host 不可变快照推导渲染槽位。 */
    fun resolveSlot(state: MapShellState): ShellSlot = when {
        state.error != null -> ShellSlot.DegradedFrame(state.error)
        state.busy -> ShellSlot.LoadingSkeleton
        state.layers.isEmpty() -> ShellSlot.EmptySkeleton
        else -> ShellSlot.Host(state.view)
    }

    /** 视图档位中文标签。 */
    fun tabLabel(view: MapView): String = when (view) {
        MapView.Planar2D -> "2D 舆图"
        MapView.Globe3D -> "3D 天球"
        MapView.Sky -> "星野"
    }

    /**
     * 切换时须释放 GPU 的上一视图名单。
     * 同视图重复切换返回空名单（宿主不重建、GPU 不重复申请）。
     */
    fun releaseRoster(current: MapView, previous: MapView): List<MapView> =
        if (current == previous) emptyList() else listOf(previous)

    /** 可见图层条数。 */
    fun layerCount(state: MapShellState): Int = state.layers.size

    /** 标签激活判定：当前壳内视图命中该档。 */
    fun isActiveTab(view: MapView, state: MapShellState): Boolean = state.view == view
}

/**
 * FU-230 三视图单壳容器 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onSwitch 切换回调（视觉层只登记意图，副作用由 host 壳收口）。
 */
@Composable
fun MapShellView(
    state: MapShellState,
    modifier: Modifier = Modifier,
    onSwitch: (MapView) -> Unit = {},
) {
    val slot = MapShellVisualPlan.resolveSlot(state)
    Column(modifier = modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            MapShellVisualPlan.TAB_ORDER.forEach { view ->
                val active = MapShellVisualPlan.isActiveTab(view, state)
                BasicText(
                    text = MapShellVisualPlan.tabLabel(view) + if (active) " ·" else "",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            when (slot) {
                is MapShellVisualPlan.ShellSlot.Host ->
                    BasicText("宿主视图：${MapShellVisualPlan.tabLabel(slot.view)}")
                MapShellVisualPlan.ShellSlot.EmptySkeleton ->
                    BasicText("骨架：舆图数据未就绪")
                MapShellVisualPlan.ShellSlot.LoadingSkeleton ->
                    BasicText("骨架：视图装载中")
                is MapShellVisualPlan.ShellSlot.DegradedFrame ->
                    BasicText(slot.message)
            }
        }
    }
}
