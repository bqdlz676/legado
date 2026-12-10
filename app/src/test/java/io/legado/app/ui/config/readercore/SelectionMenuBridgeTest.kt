package io.legado.app.ui.config.readercore

import io.legado.app.core.host.selectionmenu.MenuAction
import io.legado.app.core.host.selectionmenu.SelectionStage
import io.legado.app.ui.config.readercore.bridge.SelectionMenuBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选词菜单桥接缝单测：经 [SelectionMenuBridge] 对 core 选词菜单状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：动作项映射到 core 动作；空选保持隐藏；可用集只能收窄；
 *  - 确实走 core：选中 / 点击 / 收窄事件经桥进入 Host，驳回 / 去重 / 交换计数可观测；
 *  - 边界换算正确：端点交换标记、上下翻转阈值由 core 收口。
 */
class SelectionMenuBridgeTest {

    @Test
    fun `plain selection shows all available actions`() {
        val bridge = SelectionMenuBridge()
        // 普通选区：底边距顶 200px ≥ 翻转阈值 120px，core 不翻转（flipped=false）落 Ready；
        // 20px 会命中 <120 的翻转分支，落 Degraded FLIPPED。
        bridge.select(text = "读书", start = 1, end = 5, rectBottomPx = 200)
        assertEquals(SelectionStage.Ready, bridge.stage())
        assertTrue(bridge.state().visible)
        assertEquals(5, bridge.state().actions.size)
        assertEquals(MenuAction.COPY, bridge.state().actions.first())
    }

    @Test
    fun `blank selection is rejected and stays hidden`() {
        val bridge = SelectionMenuBridge()
        bridge.select(text = "   ", start = 1, end = 5, rectBottomPx = 20)
        assertFalse(bridge.state().visible)
        assertEquals(SelectionStage.Empty, bridge.stage())
        assertEquals(1, bridge.stats().snapshot()["rejectedCount"])
    }

    @Test
    fun `reversed endpoints are swapped by core`() {
        val bridge = SelectionMenuBridge()
        bridge.select(text = "读书", start = 5, end = 1, rectBottomPx = 20)
        assertTrue(bridge.swapped())
        assertEquals(1, bridge.stats().snapshot()["swappedCount"])
    }

    @Test
    fun `identical selection is deduplicated`() {
        val bridge = SelectionMenuBridge()
        bridge.select(text = "读书", start = 1, end = 5, rectBottomPx = 20)
        bridge.select(text = "读书", start = 1, end = 5, rectBottomPx = 20)
        assertEquals(1, bridge.stats().snapshot()["dedupCount"])
    }

    @Test
    fun `tap unavailable action is rejected after narrowing`() {
        val bridge = SelectionMenuBridge()
        bridge.select(text = "读书", start = 1, end = 5, rectBottomPx = 20)
        bridge.setAvailable(listOf(MenuAction.COPY, MenuAction.HIGHLIGHT))
        bridge.tap(MenuAction.NOTE)
        assertEquals(1, bridge.stats().snapshot()["rejectedCount"])
        assertEquals(2, bridge.state().actions.size)
    }

    @Test
    fun `clear hides menu and resets selection`() {
        val bridge = SelectionMenuBridge()
        bridge.select(text = "读书", start = 1, end = 5, rectBottomPx = 20)
        bridge.clear()
        assertFalse(bridge.state().visible)
        assertEquals(SelectionStage.Empty, bridge.stage())
    }
}
