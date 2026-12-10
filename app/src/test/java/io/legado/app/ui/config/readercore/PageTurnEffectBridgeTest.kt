package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pageturneffect.TurnKind
import io.legado.app.core.host.pageturneffect.TurnMark
import io.legado.app.ui.config.readercore.bridge.PageTurnEffectBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 翻页动效桥：初始态 / 拖拽比例镜像 / 未开始拖拽判拒。 */
class PageTurnEffectBridgeTest {

    @Test
    fun `initial state is slide idle`() {
        val bridge = PageTurnEffectBridge()
        val state = bridge.state()
        assertEquals(TurnKind.SLIDE, state.kind)
        assertFalse(state.dragging)
        assertEquals(0f, state.dragRatio, 1e-6f)
    }

    @Test
    fun `drag after begin records ratio`() {
        val bridge = PageTurnEffectBridge()
        bridge.beginDrag(0f)
        val state = bridge.drag(0.3f)
        assertTrue(state.dragging)
        assertTrue(state.dragRatio in 0f..1f)
    }

    @Test
    fun `drag without begin is rejected`() {
        val bridge = PageTurnEffectBridge()
        bridge.drag(0.5f)
        assertEquals(TurnMark.REJECTED, bridge.lastMark())
        assertFalse(bridge.state().dragging)
    }
}
