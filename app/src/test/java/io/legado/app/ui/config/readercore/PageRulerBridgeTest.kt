package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pageruler.RulerMark
import io.legado.app.core.host.pageruler.RulerSpec
import io.legado.app.core.host.pageruler.RulerStage
import io.legado.app.ui.config.readercore.bridge.PageRulerBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 行标尺桥：空态 / 测量镜像 / 非法规格落 Failed。 */
class PageRulerBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = PageRulerBridge()
        assertEquals(RulerStage.Empty, bridge.stage())
        assertEquals(RulerMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `measure records baselines`() {
        val bridge = PageRulerBridge()
        val state = bridge.measure(
            RulerSpec(charHeight = 16, lineGap = 8, paraGap = 16, topPadding = 20, bottomPadding = 20, viewportHeight = 480),
            nowMs = 1_000L,
        )
        assertTrue(state.configured)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `negative viewport lands failed`() {
        val bridge = PageRulerBridge()
        bridge.measure(
            RulerSpec(charHeight = 16, lineGap = 8, paraGap = 16, topPadding = 20, bottomPadding = 20, viewportHeight = -1),
            nowMs = 1_000L,
        )
        assertEquals(RulerStage.Failed, bridge.stage())
        assertEquals(RulerMark.INVALID, bridge.lastMark())
    }
}
