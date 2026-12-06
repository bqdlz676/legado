package io.legado.app.ui2.reading

import io.legado.app.ui2.reading.state.ReadingViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版心宽推算、内边距边界、每页行数保底与极小行高 / 零高不崩。 */
class ReadingViewportTest {

    private fun viewport(
        width: Int = 1080,
        height: Int = 1920,
        paddingHorizontal: Int = 48,
        paddingVertical: Int = 64,
        lineSpacing: Float = 1.6f,
    ) = ReadingViewport(width, height, paddingHorizontal, paddingVertical, lineSpacing)

    @Test
    fun `text width subtracts both horizontal paddings`() {
        assertEquals(984, viewport(width = 1080, paddingHorizontal = 48).textWidthPx())
    }

    @Test
    fun `text width is positive on normal viewport`() {
        assertTrue(viewport().textWidthPx() > 0)
    }

    @Test
    fun `text width zero when padding equals half width`() {
        assertEquals(0, viewport(width = 100, paddingHorizontal = 50).textWidthPx())
    }

    @Test
    fun `text width clamps non negative when padding exceeds`() {
        assertEquals(0, viewport(width = 100, paddingHorizontal = 80).textWidthPx())
    }

    @Test
    fun `lines per page divides usable height by line height`() {
        assertEquals(59, viewport(height = 1920, paddingVertical = 64).linesPerPage(30f))
    }

    @Test
    fun `lines per page at least one on tiny height`() {
        assertTrue(viewport(height = 10, paddingVertical = 0).linesPerPage(30f) >= 1)
    }

    @Test
    fun `lines per page survives tiny line height`() {
        assertTrue(viewport().linesPerPage(0.001f) >= 1)
    }

    @Test
    fun `lines per page survives negative line height`() {
        assertTrue(viewport().linesPerPage(-5f) >= 1)
    }

    @Test
    fun `lines per page one on zero height`() {
        assertEquals(1, viewport(height = 0, paddingVertical = 0).linesPerPage(24f))
    }

    @Test
    fun `lines per page exact division`() {
        assertEquals(4, viewport(height = 100, paddingVertical = 0).linesPerPage(25f))
    }

    @Test
    fun `lines per page subtracts both vertical paddings`() {
        assertEquals(
            4,
            viewport(height = 200, paddingVertical = 50).linesPerPage(25f),
        )
    }

    @Test
    fun `line spacing field is retained`() {
        assertEquals(1.6f, viewport(lineSpacing = 1.6f).lineSpacing, 0f)
    }
}
