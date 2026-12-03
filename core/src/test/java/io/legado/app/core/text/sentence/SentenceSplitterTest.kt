package io.legado.app.core.text.sentence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SentenceSplitter] 切分规则单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：半开区间 `[start, end)`、尾标点不入句、保护括号内不断、
 * 连续标点不产空句、末句无标点仍产出。每条用例标注「改坏哪条规则会让它红」。
 */
class SentenceSplitterTest {

    private val splitter = SentenceSplitter()

    @Test
    fun `four sentence punctuation each close a sentence`() {
        // 改坏任一断句符（。！？；）的分类，句数或文本就会错位。
        val source = "子曰学而时习之。有朋自远方来！人不知而不愠？温故而知新；可以为师矣"
        val sentences = splitter.split(source)

        assertEquals(5, sentences.size)
        assertEquals(
            listOf("子曰学而时习之", "有朋自远方来", "人不知而不愠", "温故而知新", "可以为师矣"),
            sentences.map { it.text },
        )
        // 区间回源：text 必为原文子串；尾标点在 end 位、不入句。
        sentences.forEach { sentence ->
            assertEquals(source.substring(sentence.start, sentence.end), sentence.text)
        }
        val first = sentences.first()
        assertEquals(0, first.start)
        assertEquals(7, first.end)
        assertEquals('。', source[first.end])
        assertFalse(first.text.contains('。'))
    }

    @Test
    fun `punctuation inside quotes does not split`() {
        // 引号保护栈失效：句内 。 会被当成句界，多出一句。
        val source = "「学而时习之。不亦说乎」有朋自远方来！"
        val sentences = splitter.split(source)

        assertEquals(2, sentences.size)
        assertEquals("「学而时习之。不亦说乎」", sentences[0].text)
        assertEquals("有朋自远方来", sentences[1].text)
        assertTrue(sentences[0].text.contains('。'))
    }

    @Test
    fun `punctuation inside book title marks does not split`() {
        // 书名号保护失效：题名内 。 会切开，句数变 2。
        val source = "读《关雎。篇首》毕。"
        val sentences = splitter.split(source)

        assertEquals(1, sentences.size)
        assertEquals("读《关雎。篇首》毕", sentences[0].text)
        assertEquals(9, sentences[0].end)

        // 开关覆写：protectBookTitle = false 时，书名号内标点照常断句。
        val unprotected = SentenceSplitter(SentenceProfile(protectBookTitle = false))
        val reopened = unprotected.split(source)
        assertEquals(2, reopened.size)
    }

    @Test
    fun `consecutive punctuation produces no empty sentence`() {
        // 连续标点处若开新句，会落一条 text 为空 / 纯标点的句。
        val source = "好好好。！？再来一句。"
        val sentences = splitter.split(source)

        assertEquals(2, sentences.size)
        assertEquals("好好好", sentences[0].text)
        assertEquals("再来一句", sentences[1].text)
        sentences.forEach { sentence -> assertTrue(sentence.text.isNotEmpty()) }
    }

    @Test
    fun `trailing sentence without punctuation is still produced`() {
        // 末句收口规则失效：文末无标点的半句会被丢掉。
        val source = "前一句。末尾一句"
        val sentences = splitter.split(source)

        assertEquals(2, sentences.size)
        assertEquals("前一句", sentences[0].text)
        assertEquals("末尾一句", sentences[1].text)
        assertEquals(source.length, sentences[1].end)
    }

    @Test
    fun `empty source yields empty list`() {
        // 空片段若造占位句，上层空数据兜底会被绕开。
        assertTrue(splitter.split("").isEmpty())
    }
}
