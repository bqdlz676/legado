package io.legado.app.ui.map.hud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HUD 叠加层显隐裁决单测：kill switch 整层关闭、子件故障隔离、整层故障与恢复。
 * 断言打在 [HudLayerState] 纯 JVM 裁决上，无 assume 跳过。
 */
class HudLayerStateTest {

    @Test
    fun `default state has layer visible`() {
        val state = HudLayerState()
        assertTrue(state.layerVisible())
        assertTrue(state.slotVisible(HudLayerSlot.COMPASS))
    }

    @Test
    fun `kill switch hidden whole layer and frees layout`() {
        val state = HudLayerState()
        state.setEnabled(false)
        assertFalse(state.layerVisible())
        assertFalse(state.slotVisible(HudLayerSlot.SCALE_BAR))
        assertFalse(state.slotVisible(HudLayerSlot.ZOOM_BAR))
        assertFalse(state.slotVisible(HudLayerSlot.COMPASS))
        assertFalse(state.slotVisible(HudLayerSlot.LEGEND))
    }

    @Test
    fun `re enable restores whole layer`() {
        val state = HudLayerState()
        state.setEnabled(false)
        state.setEnabled(true)
        assertTrue(state.layerVisible())
        assertTrue(state.slotVisible(HudLayerSlot.LEGEND))
    }

    @Test
    fun `child failure hides only its own slot`() {
        val state = HudLayerState()
        state.markChildFailed(HudLayerSlot.COMPASS)
        assertFalse(state.slotVisible(HudLayerSlot.COMPASS))
        assertTrue(state.slotVisible(HudLayerSlot.SCALE_BAR))
        assertTrue(state.slotVisible(HudLayerSlot.ZOOM_BAR))
        assertTrue(state.slotVisible(HudLayerSlot.LEGEND))
        assertTrue(state.layerVisible())
    }

    @Test
    fun `child ok restores failed slot`() {
        val state = HudLayerState()
        state.markChildFailed(HudLayerSlot.LEGEND)
        state.markChildOk(HudLayerSlot.LEGEND)
        assertTrue(state.slotVisible(HudLayerSlot.LEGEND))
    }

    @Test
    fun `layer failure hides every slot and recovery restores`() {
        val state = HudLayerState()
        state.markLayerFailed()
        assertFalse(state.layerVisible())
        assertFalse(state.slotVisible(HudLayerSlot.SCALE_BAR))
        assertFalse(state.slotVisible(HudLayerSlot.COMPASS))
        state.markLayerOk()
        assertTrue(state.layerVisible())
        assertTrue(state.slotVisible(HudLayerSlot.ZOOM_BAR))
    }
}
