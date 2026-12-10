package io.legado.app.ui.config.readercore

import io.legado.app.ui.config.readercore.bridge.ScrollBeatBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 滚动惯性桥：初始顶态 / 拖拽偏移与速度镜像。 */
class ScrollBeatBridgeTest {

    @Test
    fun `initial state sits at top`() {
        val bridge = ScrollBeatBridge()
        val state = bridge.state()
        assertEquals(0, state.offsetPx)
        assertTrue(state.atTop)
        assertFalse(state.atBottom)
    }

    @Test
    fun `drag after clamp moves offset and keeps velocity`() {
        val bridge = ScrollBeatBridge()
        bridge.clamp(100)
        bridge.drag(deltaPx = 40, dtMs = 16)
        val state = bridge.tick(nowMs = 1_000L, dtMs = 16)
        assertEquals(40, state.offsetPx)
        assertFalse(state.atTop)
        assertTrue(state.velocityPx >= 0f)
    }
}
