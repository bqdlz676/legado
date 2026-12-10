package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * D20 ② 四套主题单测：古今通用；纸白/护眼留烛光暗角，暗色/纯黑关烛光暗角；
 * 纯黑底 #000000 + 高对比白正文为明文口径，其余色板待颜色单源回填。
 */
class ReaderThemeTest {

    @Test
    fun `四套主题齐全且标签与清单行同名`() {
        assertEquals(4, ReaderTheme.entries.size)
        assertEquals("纸白", ReaderTheme.PAPER_WHITE.label)
        assertEquals("护眼", ReaderTheme.EYE_CARE.label)
        assertEquals("暗色", ReaderTheme.DARK.label)
        assertEquals("纯黑", ReaderTheme.PURE_BLACK.label)
    }

    @Test
    fun `纸白护眼留烛光暗角暗色纯黑关闭`() {
        assertEquals(true, ReaderTheme.PAPER_WHITE.showCandlelight)
        assertEquals(true, ReaderTheme.PAPER_WHITE.showVignette)
        assertEquals(true, ReaderTheme.EYE_CARE.showCandlelight)
        assertEquals(true, ReaderTheme.EYE_CARE.showVignette)

        assertFalse(ReaderTheme.DARK.showCandlelight)
        assertFalse(ReaderTheme.DARK.showVignette)
        assertFalse(ReaderTheme.PURE_BLACK.showCandlelight)
        assertFalse(ReaderTheme.PURE_BLACK.showVignette)
    }

    @Test
    fun `纯黑底白正文纸白取颜色单源色板`() {
        assertEquals(0xFF000000L, ReaderTheme.PURE_BLACK.backgroundArgb)
        assertEquals(0xFFFFFFFFL, ReaderTheme.PURE_BLACK.foregroundArgb)
        assertEquals(ComponentPalette.BG_PAGE, ReaderTheme.PAPER_WHITE.backgroundArgb)
        assertEquals(ComponentPalette.TEXT_PRIMARY, ReaderTheme.PAPER_WHITE.foregroundArgb)
    }

    @Test
    fun `护眼暗色色板待回填不臆造底色`() {
        assertNull(ReaderTheme.EYE_CARE.backgroundArgb)
        assertNull(ReaderTheme.EYE_CARE.foregroundArgb)
        assertNull(ReaderTheme.DARK.backgroundArgb)
        assertNull(ReaderTheme.DARK.foregroundArgb)
    }

    @Test
    fun `暗色保留颗粒纯黑颗粒反相入口保留`() {
        assertEquals(true, ReaderTheme.DARK.paperGrain)
        assertEquals(true, ReaderTheme.PURE_BLACK.paperGrain)
    }

    @Test
    fun `按名取主题未知名回落纸白默认`() {
        assertEquals(ReaderTheme.PAPER_WHITE, ReaderTheme.byLabel("纸白"))
        assertEquals(ReaderTheme.DARK, ReaderTheme.byLabel("暗色"))
        assertEquals(ReaderTheme.DEFAULT, ReaderTheme.PAPER_WHITE)
        assertEquals(ReaderTheme.DEFAULT, ReaderTheme.byLabel("不存在主题"))
    }
}
