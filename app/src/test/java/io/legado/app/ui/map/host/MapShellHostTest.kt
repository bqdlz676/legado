package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-230 [MapShellStore] 单测：三视图单壳切换、GPU 互斥联动、三态兜底。
 * 纯 JVM，不触 Compose / Android 运行时。
 */
class MapShellHostTest {

    @Test
    fun `初始快照为 Planar2D 空图层 非忙碌 无错误`() {
        val store = MapShellStore()
        val s = store.state
        assertEquals(MapView.Planar2D, s.view)
        assertTrue(s.layers.isEmpty())
        assertFalse(s.busy)
        assertNull(s.error)
    }

    @Test
    fun `初始判定为空数据态`() {
        assertTrue(MapShellStore().isEmpty())
        assertFalse(MapShellStore().isLoading())
        assertFalse(MapShellStore().isFailed())
    }

    @Test
    fun `Switch 到 Globe3D 后视图变更为 Globe3D`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.Switch(MapView.Globe3D))
        assertEquals(MapView.Globe3D, store.state.view)
    }

    @Test
    fun `切换释放上一视图 释放轨迹含 Planar2D`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.Switch(MapView.Sky))
        assertEquals(listOf(MapView.Planar2D), store.releasedViews())
        assertEquals(MapView.Planar2D, store.lastReleasedView())
    }

    @Test
    fun `互斥联动 门持有者由 Planar2D 切换为 Globe3D`() {
        val gate = GpuForegroundGate()
        val store = MapShellStore(gate)
        assertEquals("map-shell:Planar2D", gate.currentHolder())

        store.dispatch(MapShellAction.Switch(MapView.Globe3D))

        assertEquals("map-shell:Globe3D", gate.currentHolder())
        assertFalse(gate.isDegraded("map-shell:Planar2D"))
    }

    @Test
    fun `同一视图重复切换不释放上一视图`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.Switch(MapView.Planar2D))
        assertTrue(store.releasedViews().isEmpty())
    }

    @Test
    fun `切换成功后进入加载态 busy 为 true`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.Switch(MapView.Sky))
        assertTrue(store.state.busy)
        assertTrue(store.isLoading())
    }

    @Test
    fun `ApplyLayers 回写可见图层集合`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.ApplyLayers(setOf(Layer.WATER, Layer.STAR)))
        assertEquals(setOf(Layer.WATER, Layer.STAR), store.state.layers)
    }

    @Test
    fun `BeginLoad 置忙碌 LoadSucceeded 清忙碌与错误`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.BeginLoad)
        assertTrue(store.state.busy)
        store.dispatch(MapShellAction.LoadSucceeded)
        assertFalse(store.state.busy)
        assertNull(store.state.error)
    }

    @Test
    fun `LoadFailed 登记原因 退出忙碌态 进入失败态`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.LoadFailed("瓦片源不可用"))
        assertFalse(store.state.busy)
        assertEquals("瓦片源不可用", store.state.error)
        assertTrue(store.isFailed())
    }

    @Test
    fun `ClearError 清除失败提示`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.LoadFailed("瓦片源不可用"))
        store.dispatch(MapShellAction.ClearError)
        assertNull(store.state.error)
    }

    @Test
    fun `门被第三方占用时切换被拒绝 留在原壳并给降级静态帧文案`() {
        val gate = GpuForegroundGate()
        val store = MapShellStore(gate)
        // 阅读页抢占前台
        gate.release("map-shell:Planar2D")
        assertTrue(gate.acquire("reader-page"))

        store.dispatch(MapShellAction.Switch(MapView.Sky))

        assertEquals(MapView.Planar2D, store.state.view)
        assertEquals(MAP_SHELL_DEGRADED_MESSAGE, store.state.error)
        assertEquals("reader-page", gate.currentHolder())
    }

    @Test
    fun `释放回调被调用 参数为被切走的视图`() {
        val seen = mutableListOf<MapView>()
        val store = MapShellStore()
        store.registerViewReleaseCallback { seen += it }

        store.dispatch(MapShellAction.Switch(MapView.Globe3D))

        assertEquals(listOf(MapView.Planar2D), seen)
    }

    @Test
    fun `无门骨架下切换仍成功 不抛异常`() {
        val store = MapShellStore()
        store.dispatch(MapShellAction.Switch(MapView.Sky))
        store.dispatch(MapShellAction.Switch(MapView.Globe3D))
        assertEquals(MapView.Globe3D, store.state.view)
        assertEquals(2, store.releasedViews().size)
    }

    @Test
    fun `GPU 申请轨迹按顺序记录 owner`() {
        val gate = GpuForegroundGate()
        val store = MapShellStore(gate)
        store.dispatch(MapShellAction.Switch(MapView.Sky))
        assertEquals(
            listOf("map-shell:Planar2D", "map-shell:Sky"),
            store.acquireAttempts()
        )
    }
}
