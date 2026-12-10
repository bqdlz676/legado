package io.legado.app.ui.config.readercore

import io.legado.app.core.host.chapterprefetch.PrefetchMark
import io.legado.app.core.host.chapterprefetch.PrefetchStage
import io.legado.app.ui.config.readercore.bridge.ChapterPrefetchBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 章节预取桥：空态 / 设章镜像 / 未设章翻页判非法。 */
class ChapterPrefetchBridgeTest {

    @Test
    fun `empty snapshot starts plain and unconfigured`() {
        val bridge = ChapterPrefetchBridge()
        val state = bridge.state()
        assertEquals(-1, state.center)
        assertTrue(state.loaded.isEmpty())
        assertEquals(PrefetchStage.Empty, bridge.stage())
        assertEquals(PrefetchMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `set center mirrors index and does not fail`() {
        val bridge = ChapterPrefetchBridge()
        bridge.setCenter(index = 3, chapterCount = 10)
        val state = bridge.state()
        assertEquals(3, state.center)
        assertTrue(state.loaded.isEmpty())
        assertTrue(bridge.stage() != PrefetchStage.Failed)
    }

    @Test
    fun `next before center is rejected invalid`() {
        val bridge = ChapterPrefetchBridge()
        bridge.next()
        assertEquals(PrefetchMark.INVALID, bridge.lastMark())
        assertEquals(-1, bridge.state().center)
    }
}
