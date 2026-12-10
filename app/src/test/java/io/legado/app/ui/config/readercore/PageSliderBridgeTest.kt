package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pageslider.PageSliderMark
import io.legado.app.ui.config.readercore.bridge.PageSliderBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 页面滑杆桥：空态拖拽态 / 区间与跳转镜像 / 非法区间判非法。 */
class PageSliderBridgeTest {

    @Test
    fun `empty snapshot is not dragging`() {
        val bridge = PageSliderBridge()
        assertFalse(bridge.state().dragging)
    }

    @Test
    fun `set range and seek mirror value`() {
        val bridge = PageSliderBridge()
        bridge.setRange(min = 0, max = 20, step = 1)
        val state = bridge.seek(5)
        assertEquals(5, state.value)
        assertEquals(1, state.step)
        assertFalse(state.dragging)
    }

    @Test
    fun `invalid range is rejected invalid`() {
        val bridge = PageSliderBridge()
        bridge.setRange(min = 5, max = 1, step = 1)
        assertEquals(PageSliderMark.INVALID, bridge.lastMark())
    }
}
