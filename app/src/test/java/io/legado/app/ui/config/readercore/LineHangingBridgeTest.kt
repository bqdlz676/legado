package io.legado.app.ui.config.readercore

import io.legado.app.core.host.linehanging.LinehangingMark
import io.legado.app.core.host.linehanging.LinehangingStage
import io.legado.app.ui.config.readercore.bridge.LineHangingBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 避头尾悬挂桥：空态 / 判定镜像 / 越界切点落 Failed。 */
class LineHangingBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = LineHangingBridge()
        assertEquals(LinehangingStage.Empty, bridge.stage())
        assertEquals(LinehangingMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `analyze records one decision`() {
        val bridge = LineHangingBridge()
        val state = bridge.analyze(text = "读书，破万卷。", cutIndex = 3, nowMs = 1_000L)
        assertEquals(1, state.entries.size)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `out-of-range cut index lands failed`() {
        val bridge = LineHangingBridge()
        bridge.analyze(text = "读书", cutIndex = 99, nowMs = 1_000L)
        assertEquals(LinehangingStage.Failed, bridge.stage())
        assertEquals(LinehangingMark.FAILED, bridge.lastMark())
    }
}
