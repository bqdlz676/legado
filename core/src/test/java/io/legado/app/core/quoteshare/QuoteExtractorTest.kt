package io.legado.app.core.quoteshare

import io.legado.app.core.quoteshare.quote.QuoteAttribution
import io.legado.app.core.quoteshare.quote.QuoteCard
import io.legado.app.core.quoteshare.quote.QuoteDedupe
import io.legado.app.core.quoteshare.quote.QuoteExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 引文抽取子包测试：覆盖越界夹紧、反向区间 null、空白 null、缺作者署名、去重计数。
 * 仅使用 org.junit.Test 与 org.junit.Assert.*，不依赖 Android 与运行时时钟。
 */
class QuoteExtractorTest {

    @Test
    fun `normal extraction keeps offsets and text`() {
        val card = QuoteExtractor.extract("床前明月光，疑是地上霜。", 3, 8, "诗集", "李白", "静夜思")
        assertNotNull(card)
        assertEquals("明月光，疑", card!!.text)
        assertEquals(3, card.startOffset)
        assertEquals(8, card.endOffset)
        assertEquals("诗集", card.bookTitle)
        assertEquals("李白", card.author)
        assertEquals("静夜思", card.chapterTitle)
    }

    @Test
    fun `negative start clamps to zero`() {
        val card = QuoteExtractor.extract("abcdef", -2, 3, "书", "作者", "章")
        assertNotNull(card)
        assertEquals(0, card!!.startOffset)
        assertEquals("abc", card.text)
    }

    @Test
    fun `end beyond length clamps to length`() {
        val card = QuoteExtractor.extract("abcdef", 2, 99, "书", "作者", "章")
        assertNotNull(card)
        assertEquals(6, card!!.endOffset)
        assertEquals("cdef", card.text)
    }

    @Test
    fun `reverse interval returns null`() {
        assertNull(QuoteExtractor.extract("abcdef", 5, 2, "书", "作者", "章"))
    }

    @Test
    fun `blank whole text returns null`() {
        assertNull(QuoteExtractor.extract("   \n\t ", 0, 6, "书", "作者", "章"))
    }

    @Test
    fun `whitespace slice returns null`() {
        assertNull(QuoteExtractor.extract("ab  \n  cd", 2, 5, "书", "作者", "章"))
    }

    @Test
    fun `start equals end returns null`() {
        assertNull(QuoteExtractor.extract("abc", 1, 1, "书", "作者", "章"))
    }

    @Test
    fun `id carries book chapter and offsets`() {
        val card = QuoteExtractor.extract("abcdef", 1, 4, "书", "作者", "章")
        assertNotNull(card)
        assertEquals("书|章|1-4", card!!.id)
    }

    @Test
    fun `full length extraction`() {
        val card = QuoteExtractor.extract("hello", 0, 5, "书", "作者", "章")
        assertNotNull(card)
        assertEquals("hello", card!!.text)
    }

    @Test
    fun `missing author kept as-is by extractor`() {
        val card = QuoteExtractor.extract("abc", 0, 3, "书", "", "章")
        assertNotNull(card)
        assertEquals("", card!!.author)
    }

    @Test
    fun `both offsets out of range clamp together`() {
        val card = QuoteExtractor.extract("abc", -5, 10, "书", "作者", "章")
        assertNotNull(card)
        assertEquals(0, card!!.startOffset)
        assertEquals(3, card.endOffset)
    }

    @Test
    fun `attribution replaces blank author with anonymous`() {
        val card = QuoteCard("id", "书", "", "text", "章", 0, 4)
        assertEquals("佚名 · 章", QuoteAttribution.build(card))
    }

    @Test
    fun `attribution omits blank chapter`() {
        val card = QuoteCard("id", "书", "作者", "text", "", 0, 4)
        assertEquals("作者", QuoteAttribution.build(card))
    }

    @Test
    fun `dedupe counts removed duplicates after whitespace normalization`() {
        val a = QuoteCard("1", "书", "作者", "春  风\n又绿", "章", 0, 5)
        val b = QuoteCard("2", "书", "作者", "春风又绿", "章", 0, 5)
        val c = QuoteCard("3", "书", "作者", "不同", "章", 0, 3)
        val (kept, removed) = QuoteDedupe.unique(listOf(a, b, c))
        assertEquals(2, kept.size)
        assertEquals(1, removed)
        assertEquals("春  风\n又绿", kept[0].text)
    }

    @Test
    fun `dedupe keeps first occurrence`() {
        val a = QuoteCard("1", "书", "作者", "  同一段  ", "章", 0, 5)
        val b = QuoteCard("2", "书", "作者", "同一段", "章", 0, 5)
        val (kept, removed) = QuoteDedupe.unique(listOf(a, b))
        assertEquals(1, kept.size)
        assertEquals(1, removed)
    }
}
