package io.legado.app.ui.main.view

import io.legado.app.ui.main.host.Tab
import io.legado.app.ui.main.host.TabRouteState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-252 [TabRouteVisualPlan] 单测：三 Tab 排布、原 Tab + 原滚动位置恢复、
 * 非法快照回退阅读 Tab、快照导出与确定性。断言均给具体期望值。
 */
class TabRouteViewTest {

    private fun state(
        current: Tab = Tab.Read,
        scrollPositions: Map<String, Int> = emptyMap(),
        restored: Boolean = false,
        error: String? = null,
    ): TabRouteState = TabRouteState(
        current = current,
        scrollPositions = scrollPositions,
        restored = restored,
        error = error,
    )

    @Test
    fun `三入口固定顺序 阅读 发现 书架`() {
        val plan = TabRouteVisualPlan.plan(state())
        assertEquals(listOf(Tab.Read, Tab.Discover, Tab.Shelf), plan.entries.map { it.tab })
    }

    @Test
    fun `激活入口命中当前 Tab`() {
        val plan = TabRouteVisualPlan.plan(state(current = Tab.Discover))
        assertTrue(plan.entries.first { it.tab == Tab.Discover }.active)
        assertEquals(Tab.Discover, plan.active)
    }

    @Test
    fun `Tab 中文标签映射`() {
        assertEquals("阅读", TabRouteVisualPlan.label(Tab.Read))
        assertEquals("发现", TabRouteVisualPlan.label(Tab.Discover))
        assertEquals("书架", TabRouteVisualPlan.label(Tab.Shelf))
    }

    @Test
    fun `滚动位置随入口回读 未登记为 0`() {
        val plan = TabRouteVisualPlan.plan(
            state(current = Tab.Shelf, scrollPositions = mapOf("shelf" to 120)),
        )
        assertEquals(120, plan.entries.first { it.tab == Tab.Shelf }.scrollPosition)
        assertEquals(0, plan.entries.first { it.tab == Tab.Read }.scrollPosition)
    }

    @Test
    fun `恢复后 restored 标记透传`() {
        val plan = TabRouteVisualPlan.plan(state(restored = true))
        assertTrue(plan.restored)
    }

    @Test
    fun `恢复进行中标记由参数喂入`() {
        assertFalse(TabRouteVisualPlan.plan(state()).restoring)
        assertTrue(TabRouteVisualPlan.plan(state(), restoring = true).restoring)
    }

    @Test
    fun `失败方案携带错误原因`() {
        val plan = TabRouteVisualPlan.plan(state(error = "路由快照非法：未知 Tab 键 bogus"))
        assertTrue(plan.failed)
        assertTrue(plan.errorMessage!!.contains("bogus"))
    }

    @Test
    fun `失败态激活回退阅读 Tab`() {
        val plan = TabRouteVisualPlan.plan(state(current = Tab.Read, error = "快照非法"))
        assertEquals(TabRouteVisualPlan.FALLBACK_TAB, plan.active)
        assertEquals(Tab.Read, plan.active)
    }

    @Test
    fun `entryFor 按 Tab 回读`() {
        val host = state(current = Tab.Shelf)
        val entry = TabRouteVisualPlan.entryFor(host, Tab.Shelf)
        assertEquals(Tab.Shelf, entry.tab)
        assertTrue(entry.active)
    }

    @Test
    fun `快照回读当前键与滚动位置`() {
        val snapshot = TabRouteVisualPlan.snapshotOf(
            state(current = Tab.Shelf, scrollPositions = mapOf("shelf" to 88)),
        )
        assertEquals("shelf", snapshot.currentTabKey)
        assertEquals(88, snapshot.scrollPositions["shelf"])
    }

    @Test
    fun `恢复后其余 Tab 位置一并带回`() {
        val host = state(
            current = Tab.Shelf,
            scrollPositions = mapOf("read" to 12, "shelf" to 77),
        )
        assertEquals(12, TabRouteVisualPlan.positionOf(host, Tab.Read))
        assertEquals(77, TabRouteVisualPlan.positionOf(host, Tab.Shelf))
        assertEquals(0, TabRouteVisualPlan.positionOf(host, Tab.Discover))
    }

    @Test
    fun `非激活入口 inactive`() {
        val plan = TabRouteVisualPlan.plan(state(current = Tab.Read))
        assertFalse(plan.entries.first { it.tab == Tab.Discover }.active)
        assertFalse(plan.entries.first { it.tab == Tab.Shelf }.active)
    }

    @Test
    fun `方案只认三 Tab 封闭集 不出现未知档位`() {
        val plan = TabRouteVisualPlan.plan(state())
        assertEquals(3, plan.entries.size)
        assertEquals(TabRouteVisualPlan.TAB_ORDER, plan.entries.map { it.tab })
    }

    @Test
    fun `同状态两次方案相等 纯函数确定性`() {
        val host = state(current = Tab.Discover, scrollPositions = mapOf("discover" to 24))
        assertEquals(TabRouteVisualPlan.plan(host), TabRouteVisualPlan.plan(host))
    }

    @Test
    fun `快照键值与 Tab keyOf 闭合`() {
        assertEquals("read", Tab.keyOf(Tab.Read))
        assertEquals("discover", Tab.keyOf(Tab.Discover))
        assertEquals("shelf", Tab.keyOf(Tab.Shelf))
        val snapshot = TabRouteVisualPlan.snapshotOf(state(current = Tab.Discover))
        assertEquals(Tab.keyOf(Tab.Discover), snapshot.currentTabKey)
        assertNull(TabRouteVisualPlan.plan(state(current = Tab.Discover)).errorMessage)
    }
}
