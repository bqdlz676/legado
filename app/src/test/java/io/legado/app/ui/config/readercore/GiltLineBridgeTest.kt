package io.legado.app.ui.config.readercore

import io.legado.app.ui.config.readercore.bridge.GiltLineBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 书口描线桥：空态 / 线数镜像 / 零间距落 Failed。 */
class GiltLineBridgeTest {

    @Test
    fun `initial snapshot is null`() {
        val bridge = GiltLineBridge()
        assertNull(bridge.snapshot())
        assertNull(bridge.reason())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `diagnose mirrors line count`() {
        val bridge = GiltLineBridge()
        bridge.diagnose(width = 320, spacing = 24, nowMs = 1_000L)
        val snapshot = bridge.snapshot()
        assertEquals(13, snapshot?.lines)
    }

    @Test
    fun `zero spacing fails with null snapshot`() {
        val bridge = GiltLineBridge()
        bridge.diagnose(width = 320, spacing = 0, nowMs = 1_000L)
        assertNull(bridge.snapshot())
        assertEquals(1, bridge.stats().snapshot()["failedCount"])
    }
}
