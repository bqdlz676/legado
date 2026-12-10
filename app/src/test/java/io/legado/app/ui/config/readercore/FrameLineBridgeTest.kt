package io.legado.app.ui.config.readercore

import io.legado.app.core.host.frameline.FrameLineMark
import io.legado.app.core.host.frameline.FrameLineStage
import io.legado.app.ui.config.readercore.bridge.FrameLineBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/** 版心压线位桥：空态 / 版心镜像 / 非法版心落 Failed。 */
class FrameLineBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = FrameLineBridge()
        assertEquals(FrameLineStage.Empty, bridge.stage())
        assertEquals(FrameLineMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `setPage echoes page dimensions`() {
        val bridge = FrameLineBridge()
        val state = bridge.setPage(pageW = 320, pageH = 480, inset = 16, nowMs = 1_000L)
        assertEquals(320, state.pageW)
        assertEquals(480, state.pageH)
    }

    @Test
    fun `negative page width lands failed`() {
        val bridge = FrameLineBridge()
        bridge.setPage(pageW = -1, pageH = 480, inset = 16, nowMs = 1_000L)
        assertEquals(FrameLineStage.Failed, bridge.stage())
        assertEquals(FrameLineMark.INVALID, bridge.lastMark())
    }
}
