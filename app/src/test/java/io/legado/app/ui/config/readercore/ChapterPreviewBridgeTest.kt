package io.legado.app.ui.config.readercore

import io.legado.app.core.host.chapterpreview.ChapterPreviewMark
import io.legado.app.core.host.chapterpreview.ChapterPreviewStage
import io.legado.app.core.host.chapterpreview.PreviewEntry
import io.legado.app.ui.config.readercore.bridge.ChapterPreviewBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 章节预览桥：空态 / 清单镜像与首条选中 / 越界选中判拒。 */
class ChapterPreviewBridgeTest {

    private val sample = listOf(
        PreviewEntry(0, "卷一", "开篇"),
        PreviewEntry(1, "卷二", "转折"),
        PreviewEntry(2, "卷三", "收束"),
    )

    @Test
    fun `empty snapshot starts plain and unconfigured`() {
        val bridge = ChapterPreviewBridge()
        assertTrue(bridge.state().entries.isEmpty())
        assertEquals(-1, bridge.state().currentIndex)
        assertEquals(ChapterPreviewStage.Empty, bridge.stage())
        assertEquals(ChapterPreviewMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `data ready mirrors entries and selects first`() {
        val bridge = ChapterPreviewBridge()
        val state = bridge.dataReady(sample)
        assertEquals(3, state.entries.size)
        assertEquals(0, state.currentIndex)
        assertEquals("卷一", state.entries.first().title)
    }

    @Test
    fun `select unknown index is rejected`() {
        val bridge = ChapterPreviewBridge()
        bridge.dataReady(sample)
        bridge.select(99)
        assertEquals(ChapterPreviewMark.REJECTED, bridge.lastMark())
        assertEquals(0, bridge.state().currentIndex)
    }
}
