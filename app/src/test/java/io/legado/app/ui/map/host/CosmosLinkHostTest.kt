package io.legado.app.ui.map.host

import io.legado.app.help.artifact.registry.ArtifactRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-240 [CosmosLinkStore] 单测：双向闭环 + 状态可回溯（返回键回到进入前状态）。
 * 依赖 FU-237 [MonthLingCompute2] 与 FU-129 [ArtifactRegistry] 真实只读接线。
 */
class CosmosLinkHostTest {

    @Test
    fun `初始为未进入态 回溯栈空 星区卦位均空`() {
        val store = CosmosLinkStore()
        val state = store.currentState()
        assertEquals(CosmosDirection.IDLE, state.direction)
        assertTrue(state.backStack.isEmpty())
        assertNull(state.focusedSector)
        assertNull(state.highlightedGua)
    }

    @Test
    fun `装载核对神仙注册在册 置就绪态`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.Load)
        val state = store.currentState()
        assertTrue(state.deityAvailable)
        assertEquals(CosmosPhase.READY, state.phase)
    }

    @Test
    fun `自历法盘进入 定位到对应星区`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.Load)
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val state = store.currentState()
        assertEquals(CosmosDirection.FROM_DIAL, state.direction)
        assertEquals(2026, state.dialYear)
        assertEquals("春分", state.focusedSector)
    }

    @Test
    fun `进入前快照压入回溯栈`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        assertEquals(1, store.currentState().backStack.size)
    }

    @Test
    fun `自天球选星 记录所选星区`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        val state = store.currentState()
        assertEquals(CosmosDirection.FROM_SKY, state.direction)
        assertEquals("昴宿", state.focusedSector)
    }

    @Test
    fun `返回键从天球弹回历法盘进入前快照`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val dialState = store.currentState()
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        store.dispatch(CosmosLinkAction.Back)
        val restored = store.currentState()
        assertEquals(CosmosDirection.FROM_DIAL, restored.direction)
        assertEquals(dialState.focusedSector, restored.focusedSector)
        assertEquals(dialState.highlightedGua, restored.highlightedGua)
    }

    @Test
    fun `再次返回回到未进入态`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        store.dispatch(CosmosLinkAction.Back)
        store.dispatch(CosmosLinkAction.Back)
        assertEquals(CosmosDirection.IDLE, store.currentState().direction)
    }

    @Test
    fun `空栈返回不崩溃 保持未进入态`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.Back)
        assertEquals(CosmosDirection.IDLE, store.currentState().direction)
    }

    @Test
    fun `非法日期进入落失败态 原因登记`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 13, 40))
        val state = store.currentState()
        assertEquals(CosmosPhase.FAILED, state.phase)
        assertTrue(state.message!!.isNotBlank())
    }

    @Test
    fun `选星后回历法盘高亮当日节卦`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        val dialGua = store.currentState().highlightedGua
        store.dispatch(CosmosLinkAction.SelectStar("参宿"))
        assertEquals(dialGua, store.currentState().highlightedGua)
    }

    @Test
    fun `Reset 清空回溯栈回到未进入态`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        store.dispatch(CosmosLinkAction.SelectStar("昴宿"))
        store.dispatch(CosmosLinkAction.Reset)
        val state = store.currentState()
        assertEquals(CosmosDirection.IDLE, state.direction)
        assertTrue(state.backStack.isEmpty())
    }

    @Test
    fun `观察者随进入动作被回调`() {
        val store = CosmosLinkStore()
        var notified = 0
        store.registerObserver { notified++ }
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        assertEquals(1, notified)
    }

    @Test
    fun `装载失败落失败态 原因卡面可见`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.LoadFailed("神仙注册读取失败"))
        val state = store.currentState()
        assertEquals(CosmosPhase.FAILED, state.phase)
        assertEquals("神仙注册读取失败", state.message)
    }

    @Test
    fun `回溯栈深度随两次跨向跳转增长`() {
        val store = CosmosLinkStore()
        store.dispatch(CosmosLinkAction.EnterFromDial(2026, 3, 21))
        assertEquals(1, store.currentState().backStack.size)
        store.dispatch(CosmosLinkAction.SelectStar("心宿"))
        assertEquals(2, store.currentState().backStack.size)
    }

    @Test
    fun `FU-129 神仙注册在册 展示名为神仙`() {
        val entry = ArtifactRegistry.byId("deity")
        assertTrue(entry != null)
        assertEquals("神仙", entry!!.displayName)
    }
}
