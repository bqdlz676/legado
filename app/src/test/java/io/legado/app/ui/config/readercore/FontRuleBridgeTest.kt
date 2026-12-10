package io.legado.app.ui.config.readercore

import io.legado.app.core.host.fontrule.FontruleMark
import io.legado.app.core.host.fontrule.FontruleStage
import io.legado.app.ui.config.readercore.bridge.FontRuleBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 字号行距规则桥：空态 / 直设镜像 / 负参数落 Failed。 */
class FontRuleBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = FontRuleBridge()
        assertEquals(FontruleStage.Empty, bridge.stage())
        assertEquals(FontruleMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `setRule echoes size and ratio`() {
        val bridge = FontRuleBridge()
        val state = bridge.setRule(sizeX10 = 160, ratioX100 = 150)
        assertEquals(160, state.sizeX10)
        assertEquals(150, state.ratioX100)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `negative inputs land failed`() {
        val bridge = FontRuleBridge()
        bridge.setRule(sizeX10 = -1, ratioX100 = -1)
        assertEquals(FontruleStage.Failed, bridge.stage())
        assertEquals(FontruleMark.INVALID, bridge.lastMark())
    }
}
