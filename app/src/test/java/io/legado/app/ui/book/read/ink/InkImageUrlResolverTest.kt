package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 图片地址归一件单测（对账 I-1、E-8）。
 *
 * 覆盖：绝对地址直通、协议相对、根相对、相对路径折叠 `..`、data/file 直通、空白兜底。
 */
class InkImageUrlResolverTest {

    @Test
    fun `绝对 http 地址原样直通`() {
        assertEquals("https://example.com/a.png", InkImageUrlResolver.resolve("https://other.com/book", "https://example.com/a.png"))
        assertEquals("http://example.com/b.jpg", InkImageUrlResolver.resolve("", "http://example.com/b.jpg"))
    }

    @Test
    fun `协议相对地址继承 base 协议`() {
        val resolved = InkImageUrlResolver.resolve("https://example.com/book/ch1", "//cdn.example.com/x.png")
        assertEquals("https://cdn.example.com/x.png", resolved)
    }

    @Test
    fun `根相对地址拼到 base 域名`() {
        val resolved = InkImageUrlResolver.resolve("https://example.com/book/ch1", "/img/y.png")
        assertEquals("https://example.com/img/y.png", resolved)
    }

    @Test
    fun `相对路径折叠父级与当前目录`() {
        val resolved = InkImageUrlResolver.resolve("https://example.com/a/b/c/", "../d/./e.png")
        assertEquals("https://example.com/a/b/d/e.png", resolved)
    }

    @Test
    fun `data 与 file 地址直通 空白 src 返回空串`() {
        assertEquals("data:image/png;base64,AAA", InkImageUrlResolver.resolve("https://example.com", "data:image/png;base64,AAA"))
        assertEquals("file:///local/img.png", InkImageUrlResolver.resolve("https://example.com", "file:///local/img.png"))
        assertEquals("", InkImageUrlResolver.resolve("https://example.com", "   "))
        assertEquals("", InkImageUrlResolver.resolve(null, null))
    }

    @Test
    fun `base 无协议 相对路径按裸路径拼接`() {
        assertEquals("book/img/z.png", InkImageUrlResolver.resolve("book/ch1", "img/z.png"))
    }
}
