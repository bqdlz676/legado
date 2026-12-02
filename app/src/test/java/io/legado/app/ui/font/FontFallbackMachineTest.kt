package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体回退链解析状态机单测。
 *
 * 覆盖：单字体全命中、单字符、两级回退、部分覆盖（缺字数 + 首个缺失码点）、全链未命中降级 /
 * 关闭降级、区间合并（重叠 / 相邻）、区间相交、重复候选按名义键去重与拒绝、空链拒绝、
 * 区间倒序拒绝、越界拒绝、空文本拒绝、幂等、全 CJK 大集、优先级乱序输入、同区间重叠两候选、
 * 同优先级按名确定序、逐级命中率口径。纯 JVM 驱动 [FontFallbackMachine]，不依赖 Robolectric 与 Android 框架。
 */
class FontFallbackMachineTest {

    private fun candidate(name: String, priority: Int, vararg ranges: CodeRange) =
        FontFallbackCandidate(name, ranges.toList(), priority)

    private fun range(start: Int, end: Int) = CodeRange(start, end)

    private fun textOf(vararg codepoints: Int): String = buildString {
        codepoints.forEach { appendCodePoint(it) }
    }

    // ---------- 主路径 ----------

    @Test
    fun `single font covers all chars resolved`() {
        val chain = listOf(candidate("song", 0, range(0x0061, 0x007A)))

        val state = FontFallbackMachine.resolve("abc", chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals("song", resolved.selected.name)
        assertEquals(3, resolved.totalChars)
        assertEquals(1f, resolved.coverage, 0f)
        assertEquals(1, resolved.levelHits.size)
        assertEquals(3, resolved.levelHits.first().hitCount)
    }

    @Test
    fun `single character hit`() {
        val chain = listOf(candidate("cjk", 0, range(0x4E00, 0x4E00)))

        val state = FontFallbackMachine.resolve(textOf(0x4E00), chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals(1, resolved.totalChars)
        assertEquals(1, resolved.levelHits.first().hitCount)
    }

    @Test
    fun `two level fallback fills gaps in chain order`() {
        val chain = listOf(
            candidate("latin", 0, range(0x0061, 0x007A)),
            candidate("cjk", 1, range(0x4E00, 0x9FFF)),
        )

        val state = FontFallbackMachine.resolve("a字", chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals("latin", resolved.selected.name)
        assertEquals(2, resolved.levelHits.size)
        assertEquals(1, resolved.levelHits[0].hitCount)
        assertEquals(1, resolved.levelHits[1].hitCount)
    }

    @Test
    fun `partial coverage reports missing count and first missing codepoint`() {
        val chain = listOf(candidate("latin", 0, range(0x0061, 0x007A)))

        val state = FontFallbackMachine.resolve("a字b", chain)

        assertTrue(state is FontFallbackState.PartialCoverage)
        val partial = state as FontFallbackState.PartialCoverage
        assertEquals(3, partial.totalChars)
        assertEquals(2, partial.coveredChars)
        assertEquals(1, partial.missingChars)
        assertEquals(0x5B57, partial.firstMissingCodepoint)
    }

    @Test
    fun `chain miss degrades to system default`() {
        val chain = listOf(candidate("latin", 0, range(0x0061, 0x007A)))

        val state = FontFallbackMachine.resolve(textOf(0x5B57, 0x5B58), chain)

        assertTrue(state is FontFallbackState.ChainMiss)
        val miss = state as FontFallbackState.ChainMiss
        assertTrue(miss.degradedToSystemDefault)
        assertEquals(FontFallbackThresholds.SYSTEM_FALLBACK_NAME, miss.systemFontName)
        assertEquals(2, miss.totalChars)
    }

    @Test
    fun `chain miss without system fallback stays explicit`() {
        val chain = listOf(candidate("latin", 0, range(0x0061, 0x007A)))

        val state = FontFallbackMachine.resolve(textOf(0x5B57), chain, allowSystemFallback = false)

        assertTrue(state is FontFallbackState.ChainMiss)
        val miss = state as FontFallbackState.ChainMiss
        assertFalse(miss.degradedToSystemDefault)
        assertEquals(FontFallbackThresholds.SYSTEM_FALLBACK_NAME, miss.systemFontName)
    }

    // ---------- 区间归一与求交 ----------

    @Test
    fun `overlapping ranges are merged before intersection`() {
        val chain = listOf(
            candidate("cjk", 0, range(0x4E00, 0x4E10), range(0x4E05, 0x4E20)),
        )

        val state = FontFallbackMachine.resolve(textOf(0x4E00, 0x4E15, 0x4E20), chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals(3, resolved.levelHits.first().hitCount)
    }

    @Test
    fun `adjacent ranges are merged into one segment`() {
        val chain = listOf(
            candidate("cjk", 0, range(0x4E00, 0x4E0F), range(0x4E10, 0x4E1F)),
        )

        val state = FontFallbackMachine.resolve(textOf(0x4E10), chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals(1, resolved.levelHits.first().hitCount)
    }

    @Test
    fun `interval intersection counts covered and missing`() {
        val chain = listOf(candidate("mid", 0, range(0x4E00, 0x4E10)))

        val state = FontFallbackMachine.resolve(textOf(0x4E00, 0x4E10, 0x4E20), chain)

        assertTrue(state is FontFallbackState.PartialCoverage)
        val partial = state as FontFallbackState.PartialCoverage
        assertEquals(2, partial.coveredChars)
        assertEquals(1, partial.missingChars)
        assertEquals(0x4E20, partial.firstMissingCodepoint)
    }

    // ---------- 重复候选 ----------

    @Test
    fun `deduplicate by nominal key keeps first occurrence`() {
        val chain = listOf(
            candidate("song", 0, range(0x4E00, 0x9FFF)),
            candidate("song", 1, range(0x0061, 0x007A)),
        )

        val deduped = FontFallbackMachine.deduplicateByNominalKey(chain)

        assertEquals(1, deduped.size)
        assertEquals(0, deduped.first().priority)
        assertEquals(range(0x4E00, 0x9FFF), deduped.first().intervals.first())
    }

    @Test
    fun `duplicate candidate rejected by nominal key`() {
        val chain = listOf(
            candidate("song", 0, range(0x4E00, 0x9FFF)),
            candidate("song", 1, range(0x0061, 0x007A)),
        )

        val state = FontFallbackMachine.resolve(textOf(0x5B57), chain)

        assertTrue(state is FontFallbackState.Rejected.DuplicateCandidate)
        val rejected = state as FontFallbackState.Rejected.DuplicateCandidate
        assertEquals("song", rejected.key)
        assertTrue(rejected.reason.isNotBlank())
    }

    // ---------- 非法输入拒绝 ----------

    @Test
    fun `empty chain rejected`() {
        val state = FontFallbackMachine.resolve("abc", emptyList())

        assertTrue(state is FontFallbackState.Rejected.EmptyChain)
        assertTrue((state as FontFallbackState.Rejected).reason.isNotBlank())
    }

    @Test
    fun `reversed interval rejected`() {
        val chain = listOf(candidate("bad", 0, range(0x4E10, 0x4E00)))

        val state = FontFallbackMachine.resolve(textOf(0x4E00), chain)

        assertTrue(state is FontFallbackState.Rejected.IllegalInterval)
        val rejected = state as FontFallbackState.Rejected.IllegalInterval
        assertEquals("bad", rejected.candidateName)
        assertEquals(range(0x4E10, 0x4E00), rejected.range)
    }

    @Test
    fun `out of range interval rejected`() {
        val chain = listOf(candidate("bad", 0, range(0x4E00, 0x110000)))

        val state = FontFallbackMachine.resolve(textOf(0x4E00), chain)

        assertTrue(state is FontFallbackState.Rejected.IllegalInterval)
        val rejected = state as FontFallbackState.Rejected.IllegalInterval
        assertEquals(0x110000, rejected.range.end)
        assertTrue(rejected.reason.contains("越界"))
    }

    @Test
    fun `empty text rejected`() {
        val chain = listOf(candidate("song", 0, range(0x4E00, 0x9FFF)))

        val state = FontFallbackMachine.resolve("", chain)

        assertTrue(state is FontFallbackState.Rejected.EmptyInput)
        assertTrue((state as FontFallbackState.Rejected).reason.isNotBlank())
    }

    // ---------- 确定性与幂等 ----------

    @Test
    fun `same input yields same result idempotent`() {
        val chain = listOf(
            candidate("cjk", 1, range(0x4E00, 0x9FFF)),
            candidate("latin", 0, range(0x0061, 0x007A)),
        )

        val first = FontFallbackMachine.resolve("a字", chain)
        val second = FontFallbackMachine.resolve("a字", chain)

        assertEquals(first, second)
    }

    @Test
    fun `priority out of order input resolved by priority`() {
        val chain = listOf(
            candidate("low", 5, range(0x4E00, 0x9FFF)),
            candidate("high", 1, range(0x0061, 0x007A)),
            candidate("mid", 3, range(0x3000, 0x303F)),
        )

        val state = FontFallbackMachine.resolve("a", chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals("high", resolved.levelHits.first().candidateName)
        assertEquals(0, resolved.levelHits.first().level)
        assertEquals("high", resolved.selected.name)
    }

    @Test
    fun `overlapping ranges two candidates higher priority wins first`() {
        val chain = listOf(
            candidate("second", 1, range(0x4E00, 0x4E20)),
            candidate("first", 0, range(0x4E00, 0x4E20)),
        )

        val state = FontFallbackMachine.resolve(textOf(0x4E00), chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals("first", resolved.selected.name)
        assertEquals(1, resolved.levelHits.first { it.candidateName == "first" }.hitCount)
        assertEquals(0, resolved.levelHits.first { it.candidateName == "second" }.hitCount)
    }

    @Test
    fun `equal priority ordered by name deterministically`() {
        val chain = listOf(
            candidate("beta", 1, range(0x4E01, 0x4E01)),
            candidate("alpha", 1, range(0x4E00, 0x4E00)),
        )

        val state = FontFallbackMachine.resolve(textOf(0x4E00), chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals("alpha", resolved.levelHits.first().candidateName)
        assertEquals("alpha", resolved.selected.name)
    }

    // ---------- 大集与命中率 ----------

    @Test
    fun `large cjk set covered by two split ranges`() {
        val codepoints = (0x4E00..0x4E27).toList()
        val text = textOf(*codepoints.toIntArray())
        val chain = listOf(
            candidate("cjk-a", 0, range(0x4E00, 0x4E13)),
            candidate("cjk-b", 1, range(0x4E14, 0x4E27)),
        )

        val state = FontFallbackMachine.resolve(text, chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals(codepoints.size, resolved.totalChars)
        assertEquals(codepoints.size, resolved.levelHits.sumOf { it.hitCount })
    }

    @Test
    fun `per level hit rate divides by needed total`() {
        val chain = listOf(
            candidate("latin", 0, range(0x0061, 0x007A)),
            candidate("cjk", 1, range(0x4E00, 0x9FFF)),
        )

        val state = FontFallbackMachine.resolve("ab字", chain)

        assertTrue(state is FontFallbackState.Resolved)
        val resolved = state as FontFallbackState.Resolved
        assertEquals(3, resolved.totalChars)
        assertEquals(2 / 3f, resolved.levelHits[0].hitRate, 1e-6f)
        assertEquals(1 / 3f, resolved.levelHits[1].hitRate, 1e-6f)
    }

}
