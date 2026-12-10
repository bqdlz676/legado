package io.legado.app.ui.map.view

import io.legado.app.ui.map.host.Layer
import io.legado.app.ui.map.host.MAP_SHELL_DEGRADED_MESSAGE
import io.legado.app.ui.map.host.MapShellState
import io.legado.app.ui.map.host.MapView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-230 [MapShellVisualPlan] 单测：三视图单壳落点、切换不重建宿主、切走释放名单、三态骨架 / 降级。
 */
class MapShellViewTest {

    private fun state(
        view: MapView = MapView.Planar2D,
        busy: Boolean = false,
        error: String? = null,
    ) = MapShellState(view = view, layers = emptySet(), busy = busy, error = error)

    @Test
    fun `初始快照激活 2D 槽位为就绪宿主`() {
        val slot = MapShellVisualPlan.resolveSlot(state())
        assertTrue(slot is MapShellVisualPlan.ShellSlot.Host)
        assertEquals(MapView.Planar2D, (slot as MapShellVisualPlan.ShellSlot.Host).view)
    }

    @Test
    fun `切到 3D 槽位宿主为 Globe3D`() {
        val slot = MapShellVisualPlan.resolveSlot(state(view = MapView.Globe3D))
        assertTrue(slot is MapShellVisualPlan.ShellSlot.Host)
        assertEquals(MapView.Globe3D, (slot as MapShellVisualPlan.ShellSlot.Host).view)
    }

    @Test
    fun `切到星空槽位宿主为 Sky`() {
        val slot = MapShellVisualPlan.resolveSlot(state(view = MapView.Sky))
        assertTrue(slot is MapShellVisualPlan.ShellSlot.Host)
        assertEquals(MapView.Sky, (slot as MapShellVisualPlan.ShellSlot.Host).view)
    }

    @Test
    fun `busy 态落加载骨架槽位`() {
        val slot = MapShellVisualPlan.resolveSlot(state(busy = true))
        assertTrue(slot is MapShellVisualPlan.ShellSlot.LoadingSkeleton)
    }

    @Test
    fun `error 非空落降级静态帧槽位`() {
        val slot = MapShellVisualPlan.resolveSlot(state(error = "瓦片加载失败"))
        assertTrue(slot is MapShellVisualPlan.ShellSlot.DegradedFrame)
    }

    @Test
    fun `降级帧文案取 error 原文`() {
        val reason = "GPU 前台被占用"
        val slot = MapShellVisualPlan.resolveSlot(state(error = reason))
        assertEquals(reason, (slot as MapShellVisualPlan.ShellSlot.DegradedFrame).message)
    }

    @Test
    fun `无数据态落空骨架槽位 禁空白`() {
        val slot = MapShellVisualPlan.resolveSlot(state())
        assertTrue(slot is MapShellVisualPlan.ShellSlot.EmptySkeleton)
    }

    @Test
    fun `切走 2D 释放名单含 Planar2D`() {
        val roster = MapShellVisualPlan.releaseRoster(MapView.Globe3D, MapView.Planar2D)
        assertEquals(listOf(MapView.Planar2D), roster)
    }

    @Test
    fun `同视图重复切换释放名单为空 宿主不重建`() {
        val roster = MapShellVisualPlan.releaseRoster(MapView.Sky, MapView.Sky)
        assertTrue(roster.isEmpty())
    }

    @Test
    fun `星空切回 2D 释放名单含 Sky`() {
        val roster = MapShellVisualPlan.releaseRoster(MapView.Planar2D, MapView.Sky)
        assertEquals(listOf(MapView.Sky), roster)
    }

    @Test
    fun `档位标签顺序固定 2D 舆图 3D 天球 星野`() {
        assertEquals(
            listOf("2D 舆图", "3D 天球", "星野"),
            MapShellVisualPlan.TAB_ORDER.map { MapShellVisualPlan.tabLabel(it) },
        )
    }

    @Test
    fun `激活标签判定命中当前视图`() {
        assertTrue(MapShellVisualPlan.isActiveTab(MapView.Globe3D, state(view = MapView.Globe3D)))
    }

    @Test
    fun `非激活标签不命中`() {
        assertFalse(MapShellVisualPlan.isActiveTab(MapView.Sky, state(view = MapView.Globe3D)))
    }

    @Test
    fun `图层计数取快照 layers 条数`() {
        val withLayers = state().copy(layers = setOf(Layer.WATER))
        assertEquals(1, MapShellVisualPlan.layerCount(withLayers))
    }

    @Test
    fun `降级文案常量沿用 host 冻结值`() {
        assertEquals(MAP_SHELL_DEGRADED_MESSAGE, MapShellVisualPlan.DEGRADED_MESSAGE)
    }
}
