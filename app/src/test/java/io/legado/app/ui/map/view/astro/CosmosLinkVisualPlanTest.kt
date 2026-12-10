package io.legado.app.ui.map.view.astro

import io.legado.app.ui.map.host.CosmosDirection
import io.legado.app.ui.map.host.CosmosLinkAction
import io.legado.app.ui.map.host.CosmosLinkState
import io.legado.app.ui.map.host.CosmosLinkStore
import io.legado.app.ui.map.host.CosmosPhase
import io.legado.app.ui.map.host.CosmosSnapshot
import io.legado.app.ui.map.port.CosmosEntry
import io.legado.app.ui.map.port.InMemoryCosmosRegistryPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-240 [CosmosLinkVisualPlan] 单测：双向闭环落点、状态可回溯（返回进入前状态）、
 * 登记端口只读查询、空栈返回置灰。纯 JVM，不持 View。
 */
class CosmosLinkVisualPlanTest {

    private fun readyStore(): CosmosLinkStore = CosmosLinkStore().apply {
        dispatch(CosmosLinkAction.Load)
    }

    @Test
    fun `初始未进入 返回置灰 栈深 0 方向 IDLE`() {
        val frame = CosmosLinkVisualPlan.build(CosmosLinkState.idle())
        assertFalse(frame.backEnabled)
        assertEquals(0, frame.backDepth)
        assertEquals(CosmosDirection.IDLE, frame.direction)
    }

    @Test
    fun `自历法盘进入 方向 FROM_DIAL 星区透传`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val frame = CosmosLinkVisualPlan.build(store.currentState())
        assertEquals(CosmosDirection.FROM_DIAL, frame.direction)
        assertEquals("春分", frame.focusedSector)
    }

    @Test
    fun `进入前快照压栈 栈深 1`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        assertEquals(1, store.currentState().backStack.size)
    }

    @Test
    fun `自天球选星 方向 FROM_SKY 记录所选星区`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        val frame = CosmosLinkVisualPlan.build(store.currentState())
        assertEquals(CosmosDirection.FROM_SKY, frame.direction)
        assertEquals("昴宿", frame.focusedSector)
    }

    @Test
    fun `返回键弹回 回溯目标为进入前快照`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val dialSnapshot = store.currentState().run {
            CosmosSnapshot(direction, dialYear, dialMonth, dialDay, focusedSector, highlightedGua)
        }
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        val target = CosmosLinkVisualPlan.restoreTarget(store.currentState())
        assertNotNull(target)
        assertEquals(dialSnapshot, target)
    }

    @Test
    fun `回溯落点快照逐字段相等`() {
        val a = CosmosSnapshot(CosmosDirection.FROM_DIAL, 2026, 3, 21, "春分", "泰")
        val b = CosmosSnapshot(CosmosDirection.FROM_DIAL, 2026, 3, 21, "春分", "泰")
        assertTrue(CosmosLinkVisualPlan.snapshotMatches(a, b))
        val c = a.copy(highlightedGua = "否")
        assertFalse(CosmosLinkVisualPlan.snapshotMatches(a, c))
    }

    @Test
    fun `空栈返回置灰 不崩溃`() {
        val frame = CosmosLinkVisualPlan.build(CosmosLinkState.idle())
        assertFalse(frame.backEnabled)
        assertNull(CosmosLinkVisualPlan.restoreTarget(CosmosLinkState.idle()))
    }

    @Test
    fun `两次返回回到未进入态`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        store.dispatch(CosmosLinkAction.Back)
        store.dispatch(CosmosLinkAction.Back)
        assertEquals(CosmosDirection.IDLE, store.currentState().direction)
    }

    @Test
    fun `登记端口命中 星区标题取条目名`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val registry = InMemoryCosmosRegistryPort(
            listOf(CosmosEntry(id = "春分", title = "春分说", era = "古", summary = "摘要")),
        )
        val frame = CosmosLinkVisualPlan.build(store.currentState(), registry)
        assertEquals("春分说", frame.sectorTitle)
    }

    @Test
    fun `登记端口未命中 标题为空 回落星区 id`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val registry = InMemoryCosmosRegistryPort(emptyList())
        val frame = CosmosLinkVisualPlan.build(store.currentState(), registry)
        assertNull(frame.sectorTitle)
        assertEquals("春分", CosmosLinkVisualPlan.sectorLabel(frame.focusedSector, frame.sectorTitle))
    }

    @Test
    fun `端口为空不崩溃 标题回落`() {
        val store = readyStore()
        store.dispatch(CosmosLinkAction.SelectStar("参宿"))
        val frame = CosmosLinkVisualPlan.build(store.currentState(), null)
        assertNull(frame.sectorTitle)
        assertEquals("参宿", CosmosLinkVisualPlan.sectorLabel(frame.focusedSector, frame.sectorTitle))
    }

    @Test
    fun `入口启用需注册在册且就绪态`() {
        val readyFrame = CosmosLinkVisualPlan.build(readyStore().currentState())
        assertTrue(readyFrame.entryEnabled)
        val idleFrame = CosmosLinkVisualPlan.build(CosmosLinkState.idle())
        assertFalse(idleFrame.entryEnabled)
    }

    @Test
    fun `方向标签覆盖三态`() {
        assertEquals("未进入闭环", CosmosLinkVisualPlan.directionLabel(CosmosDirection.IDLE))
        assertEquals("自历法盘进入天球", CosmosLinkVisualPlan.directionLabel(CosmosDirection.FROM_DIAL))
        assertEquals("自天球选星回历法盘", CosmosLinkVisualPlan.directionLabel(CosmosDirection.FROM_SKY))
    }

    @Test
    fun `历法盘标签 0 年占位 有日期落年月日`() {
        assertEquals("历法盘未定位", CosmosLinkVisualPlan.dialLabel(0, 0, 0))
        assertEquals("2026 年 3 月 21 日", CosmosLinkVisualPlan.dialLabel(2026, 3, 21))
    }

    @Test
    fun `失败态原因上屏`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.LoadFailed("神仙注册读取失败"))
        val frame = CosmosLinkVisualPlan.build(store.currentState())
        assertEquals(CosmosPhase.FAILED, frame.phase)
        assertTrue(frame.showMessage)
        assertEquals("神仙注册读取失败", frame.message)
    }
}
