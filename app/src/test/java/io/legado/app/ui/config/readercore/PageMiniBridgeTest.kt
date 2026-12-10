package io.legado.app.ui.config.readercore

import io.legado.app.ui.config.readercore.bridge.PageMiniBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 迷你页导览桥：空态 / 页码映射游标与章节刻度镜像。 */
class PageMiniBridgeTest {

    @Test
    fun `empty snapshot starts unconfigured`() {
        val bridge = PageMiniBridge()
        val state = bridge.state()
        assertFalse(state.configured)
        assertEquals(0, state.chapterCount)
        assertEquals(0, state.chapterMarks.size)
    }

    @Test
    fun `map mirrors cursor and chapter marks`() {
        val bridge = PageMiniBridge()
        val state = bridge.map(
            current = 5,
            total = 20,
            chapterPages = listOf(5, 10, 15),
            nowMs = 1_000L,
        )
        assertEquals(250, state.thumbPos)
        assertEquals(3, state.chapterCount)
        assertEquals(3, state.chapterMarks.size)
    }
}
