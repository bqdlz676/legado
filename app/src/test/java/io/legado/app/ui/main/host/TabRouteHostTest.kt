package io.legado.app.ui.main.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-252 [TabRouteStore] 单测：三 Tab 切换、进程重建恢复（原 Tab + 原滚动位置）、非法快照兜底。
 */
class TabRouteHostTest {

    @Test
    fun `初始 Tab 为阅读`() {
        assertEquals(Tab.Read, TabRouteStore().currentTab())
    }

    @Test
    fun `初始为无数据态`() {
        val store = TabRouteStore()
        assertTrue(store.isEmpty())
        assertFalse(store.isRestoring())
        assertFalse(store.isFailed())
    }

    @Test
    fun `Switch 切换到发现 Tab`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.Switch(Tab.Discover))
        assertEquals(Tab.Discover, store.currentTab())
    }

    @Test
    fun `SaveScroll 登记对应 Tab 位置`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.SaveScroll(Tab.Shelf, 120))
        assertEquals(120, store.positionOf(Tab.Shelf))
    }

    @Test
    fun `未登记位置回读 0`() {
        assertEquals(0, TabRouteStore().positionOf(Tab.Discover))
    }

    @Test
    fun `快照回读当前 Tab 键与滚动位置`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.Switch(Tab.Shelf))
        store.dispatch(TabRouteAction.SaveScroll(Tab.Shelf, 88))
        val snapshot = store.snapshot()
        assertEquals("shelf", snapshot.currentTabKey)
        assertEquals(88, snapshot.scrollPositions["shelf"])
    }

    @Test
    fun `进程重建后恢复原 Tab 与原滚动位置`() {
        val origin = TabRouteStore()
        origin.dispatch(TabRouteAction.Switch(Tab.Discover))
        origin.dispatch(TabRouteAction.SaveScroll(Tab.Discover, 240))
        val snapshot = origin.snapshot()

        val restored = TabRouteStore()
        restored.dispatch(TabRouteAction.Restore(snapshot))

        assertEquals(Tab.Discover, restored.currentTab())
        assertEquals(240, restored.positionOf(Tab.Discover))
        assertTrue(restored.isRestored())
    }

    @Test
    fun `恢复后其余 Tab 位置一并带回`() {
        val origin = TabRouteStore()
        origin.dispatch(TabRouteAction.SaveScroll(Tab.Read, 12))
        origin.dispatch(TabRouteAction.SaveScroll(Tab.Shelf, 77))
        val snapshot = origin.snapshot()

        val restored = TabRouteStore()
        restored.restore(snapshot)

        assertEquals(12, restored.positionOf(Tab.Read))
        assertEquals(77, restored.positionOf(Tab.Shelf))
    }

    @Test
    fun `BeginRestore 进入恢复加载态`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.BeginRestore)
        assertTrue(store.isRestoring())
    }

    @Test
    fun `非法快照键落失败态并回退阅读 Tab`() {
        val store = TabRouteStore()
        store.restore(TabRouteSnapshot(currentTabKey = "unknown-tab", emptyMap()))
        assertTrue(store.isFailed())
        assertEquals(Tab.Read, store.currentTab())
        assertFalse(store.isRestored())
    }

    @Test
    fun `非法快照失败原因携带未知键`() {
        val store = TabRouteStore()
        store.restore(TabRouteSnapshot(currentTabKey = "bogus", emptyMap()))
        assertTrue(store.currentError()!!.contains("bogus"))
    }

    @Test
    fun `ClearError 清除失败原因`() {
        val store = TabRouteStore()
        store.restore(TabRouteSnapshot(currentTabKey = "bad", emptyMap()))
        store.dispatch(TabRouteAction.ClearError)
        assertEquals(null, store.currentError())
        assertFalse(store.isFailed())
    }

    @Test
    fun `多次 SaveScroll 覆盖旧位置`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.SaveScroll(Tab.Read, 30))
        store.dispatch(TabRouteAction.SaveScroll(Tab.Read, 60))
        assertEquals(60, store.positionOf(Tab.Read))
    }

    @Test
    fun `位置入参负数钳到 0`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.SaveScroll(Tab.Shelf, -9))
        assertEquals(0, store.positionOf(Tab.Shelf))
    }

    @Test
    fun `合法恢复后退出加载态`() {
        val store = TabRouteStore()
        store.dispatch(TabRouteAction.BeginRestore)
        store.restore(TabRouteSnapshot("read", mapOf("read" to 5)))
        assertFalse(store.isRestoring())
    }

    @Test
    fun `三 Tab 键值映射闭合`() {
        assertEquals("read", Tab.keyOf(Tab.Read))
        assertEquals("discover", Tab.keyOf(Tab.Discover))
        assertEquals("shelf", Tab.keyOf(Tab.Shelf))
        assertEquals(Tab.Read, Tab.fromKey("read"))
        assertEquals(Tab.Shelf, Tab.fromKey("shelf"))
    }
}
