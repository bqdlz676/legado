package io.legado.app.ui.config.readercore

import io.legado.app.core.host.linemark.LinemarkMark
import io.legado.app.core.host.linemark.LinemarkStage
import io.legado.app.ui.config.readercore.bridge.LineMarkBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 批注线定位桥：空态 / 定位镜像 / 非正页高落 Failed。 */
class LineMarkBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = LineMarkBridge()
        assertEquals(LinemarkStage.Empty, bridge.stage())
        assertEquals(LinemarkMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `locate mirrors placements`() {
        val bridge = LineMarkBridge()
        val state = bridge.locate(
            offsets = listOf(0.2f, 0.5f),
            marginTop = 20f,
            marginBottom = 20f,
            lineHeight = 24f,
            pageHeight = 480f,
            nowMs = 1_000L,
        )
        assertEquals(2, state.placements.size)
        assertEquals(480f, state.pageHeight, 0.001f)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `negative page height lands failed`() {
        val bridge = LineMarkBridge()
        bridge.locate(
            offsets = listOf(0.2f),
            marginTop = 20f,
            marginBottom = 20f,
            lineHeight = 24f,
            pageHeight = -1f,
            nowMs = 1_000L,
        )
        assertEquals(LinemarkStage.Failed, bridge.stage())
        assertEquals(LinemarkMark.FAILED, bridge.lastMark())
    }
}
