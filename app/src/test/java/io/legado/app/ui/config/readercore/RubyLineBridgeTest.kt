package io.legado.app.ui.config.readercore

import io.legado.app.core.host.rubyline.RubyLineMark
import io.legado.app.core.host.rubyline.RubylineStage
import io.legado.app.ui.config.readercore.bridge.RubyLineBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 注音行排桥：空态 / 分行镜像 / 非正尺寸落 Failed。 */
class RubyLineBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = RubyLineBridge()
        assertEquals(RubylineStage.Empty, bridge.stage())
        assertEquals(RubyLineMark.FIT, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `line mirrors batch count and capacity`() {
        val bridge = RubyLineBridge()
        val state = bridge.line(
            unitHeight = 10,
            lineHeight = 24,
            maxWidth = 300,
            unitWidth = 10,
            unitCount = 20,
            nowMs = 1_000L,
        )
        assertTrue(state.lineCount >= 1)
        assertTrue(state.capacity >= 0)
    }

    @Test
    fun `non-positive unit height lands failed`() {
        val bridge = RubyLineBridge()
        bridge.line(
            unitHeight = -1,
            lineHeight = 24,
            maxWidth = 300,
            unitWidth = 10,
            unitCount = 20,
            nowMs = 1_000L,
        )
        assertEquals(RubylineStage.Failed, bridge.stage())
        assertEquals(RubyLineMark.FAILED, bridge.lastMark())
    }
}
