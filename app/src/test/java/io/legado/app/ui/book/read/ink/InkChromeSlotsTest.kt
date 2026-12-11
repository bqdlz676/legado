package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 页眉页脚槽位 / 模板选取 / 可见性单测（离线 JVM）。
 */
class InkChromeSlotsTest {

    @Test
    fun `自定义模板优先于旧类型编号`() {
        val binding = ChromeBinding(
            region = ChromeRegion.Header,
            slot = ChromeSlot.Left,
            legacyType = 2,
            customTemplate = "{书名} · {章节}",
        )
        assertEquals("{书名} · {章节}", InkChrome.templateFor(binding))
    }

    @Test
    fun `无自定义模板时回落到保留件 legacy 模板`() {
        val chapter = ChromeBinding(ChromeRegion.Footer, ChromeSlot.Left, legacyType = 1)
        assertEquals("{章节}", InkChrome.templateFor(chapter))
        val time = ChromeBinding(ChromeRegion.Header, ChromeSlot.Middle, legacyType = 2)
        assertEquals("{时间}", InkChrome.templateFor(time))
        val book = ChromeBinding(ChromeRegion.Header, ChromeSlot.Right, legacyType = 7)
        assertEquals("{书名}", InkChrome.templateFor(book))
    }

    @Test
    fun `非 null 模板原样采用 空串与空白不回落 legacy`() {
        val blank = ChromeBinding(
            ChromeRegion.Header, ChromeSlot.Left, legacyType = 1, customTemplate = "   ",
        )
        assertEquals("   ", InkChrome.templateFor(blank))
        val empty = ChromeBinding(
            ChromeRegion.Header, ChromeSlot.Left, legacyType = 1, customTemplate = "",
        )
        assertEquals("", InkChrome.templateFor(empty))
    }

    @Test
    fun `页眉可见性按模式与状态栏状态派生`() {
        assertEquals(true, InkChrome.headerVisible(HeaderMode.SHOW, statusBarVisible = false))
        assertEquals(false, InkChrome.headerVisible(HeaderMode.HIDE, statusBarVisible = false))
        assertEquals(false, InkChrome.headerVisible(HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = true))
        assertEquals(true, InkChrome.headerVisible(HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = false))
    }

    @Test
    fun `页脚仅隐藏模式不可见`() {
        assertEquals(true, InkChrome.footerVisible(FooterMode.SHOW))
        assertEquals(false, InkChrome.footerVisible(FooterMode.HIDE))
    }

    @Test
    fun `页眉隐藏模式不看状态栏始终隐藏`() {
        assertEquals(false, InkChrome.headerVisible(HeaderMode.HIDE, statusBarVisible = true))
        assertEquals(false, InkChrome.headerVisible(HeaderMode.HIDE, statusBarVisible = false))
    }

    @Test
    fun `页脚未知模式按显示处理`() {
        assertEquals(true, InkChrome.footerVisible(99))
    }

    @Test
    fun `边距字段名按区域映射到保留件 Config`() {
        assertEquals("headerPaddingTop", InkChrome.paddingField(ChromeRegion.Header, InkChrome.PaddingSide.TOP))
        assertEquals("footerPaddingRight", InkChrome.paddingField(ChromeRegion.Footer, InkChrome.PaddingSide.RIGHT))
    }

    @Test
    fun `页眉页脚其余边距字段名齐全`() {
        assertEquals("headerPaddingBottom", InkChrome.paddingField(ChromeRegion.Header, InkChrome.PaddingSide.BOTTOM))
        assertEquals("headerPaddingLeft", InkChrome.paddingField(ChromeRegion.Header, InkChrome.PaddingSide.LEFT))
        assertEquals("footerPaddingTop", InkChrome.paddingField(ChromeRegion.Footer, InkChrome.PaddingSide.TOP))
        assertEquals("footerPaddingLeft", InkChrome.paddingField(ChromeRegion.Footer, InkChrome.PaddingSide.LEFT))
    }
}
