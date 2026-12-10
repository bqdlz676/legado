package io.legado.app.core.quoteshare

import io.legado.app.core.quoteshare.quote.QuoteCard
import io.legado.app.core.quoteshare.share.ShareChannel
import io.legado.app.core.quoteshare.share.ShareChannelMap
import io.legado.app.core.quoteshare.share.ShareSanitizer
import io.legado.app.core.quoteshare.share.ShareTextBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分享载荷子包测试：覆盖句子边界截断、maxChars 兜底、通道优先级全空、控制字符清洗。
 * 仅使用 org.junit.Test 与 org.junit.Assert.*；时间以 nowMs 入参传入，不读时钟。
 */
class ShareTextBuilderTest {

    private fun card(text: String, chapter: String = "章", author: String = "作者"): QuoteCard =
        QuoteCard("id", "书名", author, text, chapter, 0, text.length)

    @Test
    fun `build without truncation keeps full body and footer`() {
        val payload = ShareTextBuilder.build(card("第一句。第二句！第三句？"), 0, true, 1700000000000L)
        assertEquals("第一句。第二句！第三句？", payload.body)
        assertFalse(payload.truncated)
        assertEquals("书名｜作者 · 章｜1700000000000", payload.footer)
        assertEquals("书名", payload.title)
    }

    @Test
    fun `maxChars zero means no truncation and footer off leaves empty footer`() {
        val payload = ShareTextBuilder.build(card("长短不论"), 0, false, 1L)
        assertFalse(payload.truncated)
        assertEquals("", payload.footer)
        assertEquals("长短不论", payload.body)
    }

    @Test
    fun `truncate at sentence boundary`() {
        val payload = ShareTextBuilder.build(card("第一句。第二句！第三句？"), 6, true, 1L)
        assertTrue(payload.truncated)
        assertEquals("第一句。", payload.body)
    }

    @Test
    fun `truncate hard when no boundary inside head`() {
        val payload = ShareTextBuilder.build(card("一二三四五六七八九十"), 5, false, 1L)
        assertTrue(payload.truncated)
        assertEquals("一二三四五", payload.body)
    }

    @Test
    fun `quote field keeps original full text`() {
        val payload = ShareTextBuilder.build(card("原文完整保留"), 3, false, 1L)
        assertEquals("原文完整保留", payload.quote)
    }

    @Test
    fun `title falls back to chapter then placeholder`() {
        val withChapter = QuoteCard("id", "", "作者", "text", "章名", 0, 4)
        assertEquals("章名", ShareTextBuilder.build(withChapter, 0, false, 1L).title)
        val bare = QuoteCard("id", "", "作者", "text", "", 0, 4)
        assertEquals("引文", ShareTextBuilder.build(bare, 0, false, 1L).title)
    }

    @Test
    fun `channel priority picks first available`() {
        assertEquals(ShareChannel.TEXT, ShareChannelMap.resolve(setOf(ShareChannel.TEXT, ShareChannel.IMAGE)))
        assertEquals(ShareChannel.LINK, ShareChannelMap.resolve(setOf(ShareChannel.LINK, ShareChannel.CLIPBOARD)))
        assertEquals(ShareChannel.CLIPBOARD, ShareChannelMap.resolve(setOf(ShareChannel.CLIPBOARD)))
        assertEquals(ShareChannel.IMAGE, ShareChannelMap.resolve(setOf(ShareChannel.IMAGE)))
    }

    @Test
    fun `empty available falls back to clipboard`() {
        assertEquals(ShareChannel.CLIPBOARD, ShareChannelMap.resolve(emptySet()))
    }

    @Test
    fun `sanitizer strips control characters`() {
        assertEquals("ab", ShareSanitizer.sanitize("a\u0001b\u0002"))
    }

    @Test
    fun `sanitizer trims leading and trailing whitespace`() {
        assertEquals("abc", ShareSanitizer.sanitize("  \n abc \t "))
    }

    @Test
    fun `sanitizer folds consecutive blank lines into one`() {
        assertEquals("x\n\ny", ShareSanitizer.sanitize("x\n\n\n\ny"))
    }

    @Test
    fun `sanitizer does not alter visible text`() {
        val visible = "阳春布德泽，万物生光辉。"
        assertEquals(visible, ShareSanitizer.sanitize(visible))
    }
}
