package io.legado.app.ui2.reading

import io.legado.app.ui2.reading.state.EmptyReason
import io.legado.app.ui2.reading.state.emptyHint
import io.legado.app.ui2.reading.state.formatChapterLabel
import io.legado.app.ui2.reading.state.formatProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 进度格式化边界、章节标签首尾与越界、三档空态文案互不相同且非空。 */
class ReadingFormatTest {

    @Test
    fun `progress zero formats to 0 0 percent`() {
        assertEquals("0.0%", formatProgress(0f))
    }

    @Test
    fun `progress full formats to 100 percent`() {
        assertEquals("100.0%", formatProgress(1f))
    }

    @Test
    fun `progress near zero rounds down to 0 0 percent`() {
        assertEquals("0.0%", formatProgress(0.0004f))
    }

    @Test
    fun `progress near full rounds up to 100 percent`() {
        assertEquals("100.0%", formatProgress(0.9996f))
    }

    @Test
    fun `progress half formats to 50 percent`() {
        assertEquals("50.0%", formatProgress(0.5f))
    }

    @Test
    fun `negative progress clamps to zero`() {
        assertEquals("0.0%", formatProgress(-0.2f))
    }

    @Test
    fun `overflow progress clamps to full`() {
        assertEquals("100.0%", formatProgress(1.4f))
    }

    @Test
    fun `chapter label first chapter shows index one`() {
        val label = formatChapterLabel(index = 1, total = 12)
        assertTrue(label.contains("第 1 章"))
        assertTrue(label.contains("共 12 章"))
    }

    @Test
    fun `chapter label last chapter shows total`() {
        assertEquals("第 12 章 · 共 12 章", formatChapterLabel(index = 12, total = 12))
    }

    @Test
    fun `chapter label empty total returns dash placeholder`() {
        assertEquals("-", formatChapterLabel(index = 3, total = 0))
    }

    @Test
    fun `chapter label out of range index clamps to total`() {
        assertEquals("第 12 章 · 共 12 章", formatChapterLabel(index = 99, total = 12))
    }

    @Test
    fun `chapter label negative index clamps to first`() {
        assertEquals("第 1 章 · 共 12 章", formatChapterLabel(index = -3, total = 12))
    }

    @Test
    fun `no book hint is non empty`() {
        assertTrue(emptyHint(EmptyReason.NoBook).isNotEmpty())
    }

    @Test
    fun `no content hint is non empty`() {
        assertTrue(emptyHint(EmptyReason.NoContent).isNotEmpty())
    }

    @Test
    fun `filtered out hint is non empty`() {
        assertTrue(emptyHint(EmptyReason.FilteredOut).isNotEmpty())
    }

    @Test
    fun `three hints are pairwise distinct`() {
        val noBook = emptyHint(EmptyReason.NoBook)
        val noContent = emptyHint(EmptyReason.NoContent)
        val filtered = emptyHint(EmptyReason.FilteredOut)
        assertNotEquals(noBook, noContent)
        assertNotEquals(noBook, filtered)
        assertNotEquals(noContent, filtered)
    }
}
