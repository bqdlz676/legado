package io.legado.app.ui.config.readercore

import io.legado.app.core.host.fontpreview.FontpreviewMark
import io.legado.app.core.host.fontpreview.FontpreviewStage
import io.legado.app.ui.config.readercore.bridge.FontPreviewBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 字号预览桥：空态 / 装配镜像 / 版面尺寸非法落 Failed。 */
class FontPreviewBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = FontPreviewBridge()
        assertEquals(FontpreviewStage.Empty, bridge.stage())
        assertEquals(FontpreviewMark.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `assemble echoes size and ratio`() {
        val bridge = FontPreviewBridge()
        val state = bridge.assemble(
            sizeX10 = 160,
            ratioX100 = 150,
            pageWidthPx = 320,
            pageHeightPx = 480,
            text = "读书破万卷",
        )
        assertEquals(160, state.sizeX10)
        assertEquals(150, state.ratioX100)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `undersized page side lands failed`() {
        val bridge = FontPreviewBridge()
        bridge.assemble(
            sizeX10 = 160,
            ratioX100 = 150,
            pageWidthPx = 100,
            pageHeightPx = 480,
            text = "读书",
        )
        assertEquals(FontpreviewStage.Failed, bridge.stage())
        assertEquals(FontpreviewMark.INVALID, bridge.lastMark())
    }
}
