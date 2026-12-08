package io.legado.app.core.glossary.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 归一化 / 别名 / 词条表覆盖保位测试。
 * 覆盖：全角转换、大小写、零宽字符、别名未命中、upsert 覆盖保位。
 */
class TermNormalizerTest {

    @Test
    fun `trims leading and trailing whitespace`() {
        assertEquals("词", TermNormalizer.normalize("  词  "))
    }

    @Test
    fun `fullwidth letters convert to halfwidth and lowercase`() {
        assertEquals("abc", TermNormalizer.normalize("ＡＢＣ"))
    }

    @Test
    fun `fullwidth digits convert to halfwidth`() {
        assertEquals("123", TermNormalizer.normalize("１２３"))
    }

    @Test
    fun `fullwidth space becomes normal space`() {
        assertEquals("a b", TermNormalizer.normalize("a　b"))
    }

    @Test
    fun `uppercase english lowercased`() {
        assertEquals("hello", TermNormalizer.normalize("HELLO"))
    }

    @Test
    fun `chinese characters untouched`() {
        assertEquals("汉字词语", TermNormalizer.normalize("汉字词语"))
    }

    @Test
    fun `zero width space removed`() {
        assertEquals("ab", TermNormalizer.normalize("a\u200Bb"))
    }

    @Test
    fun `bom zero width removed`() {
        assertEquals("ab", TermNormalizer.normalize("\uFEFFab\uFEFF"))
    }

    @Test
    fun `consecutive whitespace collapsed to single space`() {
        assertEquals("a b c", TermNormalizer.normalize("a  b\t c"))
    }

    @Test
    fun `alias hit resolves to main word`() {
        assertEquals("主词", TermAliasLink.resolve("异体", mapOf("异体" to "主词")))
    }

    @Test
    fun `alias miss falls back to normalized original`() {
        assertEquals("未收录", TermAliasLink.resolve(" 未收录 ", emptyMap()))
    }

    @Test
    fun `alias lookup uses normalized key`() {
        assertEquals("allies", TermAliasLink.resolve(" Ａlly ", mapOf("ally" to "allies")))
    }

    @Test
    fun `upsert existing id replaces and keeps position`() {
        val a = TermEntry("1", "甲", "", "定义甲", emptyList())
        val b = TermEntry("2", "乙", "", "定义乙", emptyList())
        val b2 = b.copy(definition = "定义乙新")
        val result = TermStore.upsert(listOf(a, b), b2)
        assertEquals(2, result.size)
        assertEquals("1", result[0].id)
        assertEquals("定义乙新", result[1].definition)
    }

    @Test
    fun `upsert new id appends`() {
        val a = TermEntry("1", "甲", "", "", emptyList())
        val b = TermEntry("2", "乙", "", "", emptyList())
        val result = TermStore.upsert(listOf(a), b)
        assertEquals(2, result.size)
        assertEquals("2", result[1].id)
    }

    @Test
    fun `upsert same word different id appends without exception`() {
        val a = TermEntry("1", "苹果", "", "", emptyList())
        val b = TermEntry("2", "苹果", "", "", emptyList())
        val result = TermStore.upsert(listOf(a), b)
        assertEquals(2, result.size)
        assertTrue(result.any { it.id == "2" })
    }
}
