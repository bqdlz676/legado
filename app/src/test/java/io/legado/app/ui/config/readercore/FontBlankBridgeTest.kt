package io.legado.app.ui.config.readercore

import io.legado.app.core.host.fontblank.BlankReason
import io.legado.app.core.host.fontblank.FontblankStage
import io.legado.app.ui.config.readercore.bridge.FontBlankBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 字号空态桥：空态 / 评估镜像 / 损坏标志落 Failed。 */
class FontBlankBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = FontBlankBridge()
        assertEquals(FontblankStage.Empty, bridge.stage())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `evaluate moves off initial reason`() {
        val bridge = FontBlankBridge()
        val state = bridge.evaluate(sizeX10 = 160, widthPx = 320, corruptFlag = 0)
        assertNotEquals(BlankReason.INITIAL, state.reason)
    }

    @Test
    fun `corrupt flag lands failed`() {
        val bridge = FontBlankBridge()
        val state = bridge.evaluate(sizeX10 = 160, widthPx = 320, corruptFlag = 1)
        assertEquals(BlankReason.SETTING_CORRUPT, state.reason)
        assertEquals(FontblankStage.Failed, bridge.stage())
    }
}
