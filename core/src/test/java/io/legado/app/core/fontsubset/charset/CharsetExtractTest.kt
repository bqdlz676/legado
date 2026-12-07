package io.legado.app.core.fontsubset.charset

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字符子集 · 取字符集 / 去重排序 / 代理对保护 单测（纯 JVM，只用 org.junit）。
 * 覆盖：BMP 与 astral 码位提取、孤立代理半符留痕、去重升序、代理对计数、复核回执与域校验。
 */
class CharsetExtractTest {

    // —— CharsetExtract 码位提取 ——

    @Test
    fun `extract ascii yields one token per code unit`() {
        val tokens = CharsetExtract.extract("ab")
        assertEquals(2, tokens.size)
        assertEquals('a'.code, tokens[0].codepoint)
        assertFalse(tokens[0].astral)
        assertFalse(tokens[0].isolatedHalf)
    }

    @Test
    fun `extract han codepoint as bmp token`() {
        val tokens = CharsetExtract.extract("汉")
        assertEquals(1, tokens.size)
        assertEquals(0x6C49, tokens[0].codepoint)
        assertFalse(tokens[0].astral)
    }

    @Test
    fun `extract emoji surrogate pair as one astral token`() {
        val tokens = CharsetExtract.extract("😀")
        assertEquals(1, tokens.size)
        assertEquals(0x1F600, tokens[0].codepoint)
        assertTrue(tokens[0].astral)
    }

    @Test
    fun `extract isolated high surrogate marked broken`() {
        val text = String(charArrayOf(0xD83D.toChar()))
        val tokens = CharsetExtract.extract(text)
        assertEquals(1, tokens.size)
        assertTrue(tokens[0].isolatedHalf)
        assertEquals(CharToken.BROKEN, tokens[0].codepoint)
    }

    @Test
    fun `extract isolated low surrogate marked broken`() {
        val text = String(charArrayOf(0xDE00.toChar()))
        val tokens = CharsetExtract.extract(text)
        assertTrue(tokens[0].isolatedHalf)
        assertFalse(tokens[0].astral)
    }

    // —— CharsetDedupe 去重排序 ——

    @Test
    fun `collect drops duplicate codepoints`() {
        val tokens = CharsetExtract.extract("aab")
        val set = CharsetDedupe.collect(tokens)
        assertEquals(2, set.distinct)
    }

    @Test
    fun `collect outputs ascending sorted codepoints`() {
        val tokens = listOf(
            CharToken(3, astral = false, isolatedHalf = false),
            CharToken(1, astral = false, isolatedHalf = false),
            CharToken(2, astral = false, isolatedHalf = false),
            CharToken(1, astral = false, isolatedHalf = false),
        )
        val set = CharsetDedupe.collect(tokens)
        assertEquals(listOf(1, 2, 3), set.codepoints)
    }

    @Test
    fun `collect counts surrogate pairs`() {
        val tokens = CharsetExtract.extract("汉😀")
        val set = CharsetDedupe.collect(tokens)
        assertEquals(1, set.surrogatePairs)
        assertEquals(2, set.distinct)
    }

    @Test
    fun `collect counts malformed halves and flags malformed`() {
        val tokens = listOf(
            CharToken('a'.code, astral = false, isolatedHalf = false),
            CharToken(CharToken.BROKEN, astral = false, isolatedHalf = true),
        )
        val set = CharsetDedupe.collect(tokens)
        assertEquals(1, set.malformedHalves)
        assertTrue(set.malformed)
    }

    @Test
    fun `collect empty text returns empty set`() {
        val set = CharsetDedupe.collect(emptyList())
        assertEquals(0, set.distinct)
        assertFalse(set.malformed)
    }

    @Test
    fun `sortedUnique dedupes and sorts bare codepoints`() {
        assertEquals(listOf(1, 2), CharsetDedupe.sortedUnique(listOf(2, 1, 2)))
    }

    // —— CharsetProtect 复核保护 ——

    @Test
    fun `protect reports intact for clean tokens`() {
        val tokens = CharsetExtract.extract("汉a")
        val report = CharsetProtect.protect(tokens)
        assertTrue(report.intact)
        assertEquals(emptyList<Int>(), report.brokenIndexes)
        assertEquals(2, report.validTokens.size)
    }

    @Test
    fun `protect lists broken half indexes and excludes them`() {
        val tokens = listOf(
            CharToken('a'.code, astral = false, isolatedHalf = false),
            CharToken(CharToken.BROKEN, astral = false, isolatedHalf = true),
        )
        val report = CharsetProtect.protect(tokens)
        assertFalse(report.intact)
        assertEquals(listOf(1), report.brokenIndexes)
        assertEquals(1, report.validTokens.size)
    }

    @Test
    fun `protect flags out of domain codepoint as broken`() {
        val tokens = listOf(CharToken(0x110000, astral = false, isolatedHalf = false))
        val report = CharsetProtect.protect(tokens)
        assertEquals(listOf(0), report.brokenIndexes)
        assertTrue(report.validTokens.isEmpty())
    }

    @Test
    fun `inDomain bounds check`() {
        assertTrue(CharsetProtect.inDomain(0))
        assertTrue(CharsetProtect.inDomain(0x10FFFF))
        assertFalse(CharsetProtect.inDomain(-1))
        assertFalse(CharsetProtect.inDomain(0x110000))
    }
}
