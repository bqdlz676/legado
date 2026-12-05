package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体字形覆盖缺失率与回退候选择优裁决器单测。
 *
 * 覆盖：全命中达标、字符集去重（重复出现只计一次）、空白不计入分母、代理对计一个码位、
 * 门槛恰等边界达标、并列按名义键字典序择优、择优不依赖输入次序、回报按输入序、
 * 低于门槛需回退、缺失码位扫描序、缺失率与覆盖率互补、重复裁决幂等、门槛参数覆盖；
 * 拒绝分支：空文本、纯空白（分母零）、空候选表、门槛越界、孤立半代理、空白候选键。
 * 纯 JVM 驱动 [FontGlyphCoverageJudger]，不依赖 Robolectric 与 Android 框架。
 */
class FontGlyphCoverageJudgerTest {

    private fun candidate(name: String, vararg codepoints: Int) =
        FontGlyphCoverageCandidate(name, codepoints.toSet())

    private fun textOf(vararg codepoints: Int): String = buildString {
        codepoints.forEach { appendCodePoint(it) }
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `empty text rejected`() {
        val state = FontGlyphCoverageJudger.judge("", listOf(candidate("song", 0x4E00)))

        assertTrue(state is FontGlyphCoverageState.Rejected.EmptyText)
    }

    @Test
    fun `whitespace only text rejected as empty charset`() {
        val state = FontGlyphCoverageJudger.judge("  \t\n ", listOf(candidate("song", 0x4E00)))

        assertTrue(state is FontGlyphCoverageState.Rejected.EmptyCharset)
    }

    @Test
    fun `empty candidate list rejected`() {
        val state = FontGlyphCoverageJudger.judge("字", emptyList())

        assertTrue(state is FontGlyphCoverageState.Rejected.EmptyCandidates)
    }

    @Test
    fun `threshold below zero rejected`() {
        val state = FontGlyphCoverageJudger.judge("字", listOf(candidate("song", 0x4E00)), threshold = -0.1f)

        assertTrue(state is FontGlyphCoverageState.Rejected.InvalidThreshold)
    }

    @Test
    fun `threshold above one rejected`() {
        val state = FontGlyphCoverageJudger.judge("字", listOf(candidate("song", 0x4E00)), threshold = 1.2f)

        assertTrue(state is FontGlyphCoverageState.Rejected.InvalidThreshold)
    }

    @Test
    fun `orphan high surrogate rejected`() {
        val text = buildString {
            append('A')
            append('\uD83D')
        }

        val state = FontGlyphCoverageJudger.judge(text, listOf(candidate("song", 0x4E00)))

        assertTrue(state is FontGlyphCoverageState.Rejected.OrphanSurrogate)
        assertEquals(0xD83D, (state as FontGlyphCoverageState.Rejected.OrphanSurrogate).strayUnit)
    }

    @Test
    fun `blank candidate name rejected with index`() {
        val state = FontGlyphCoverageJudger.judge(
            "字",
            listOf(candidate("song", 0x4E00), candidate("  ", 0x4E00)),
        )

        assertTrue(state is FontGlyphCoverageState.Rejected.BlankCandidateName)
        assertEquals(1, (state as FontGlyphCoverageState.Rejected.BlankCandidateName).index)
    }

    // ---------- 达标主路径 ----------

    @Test
    fun `single candidate covers all satisfied`() {
        val state = FontGlyphCoverageJudger.judge(
            "abc",
            listOf(candidate("latin", 0x0061, 0x0062, 0x0063)),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        val satisfied = state as FontGlyphCoverageState.Satisfied
        assertEquals("latin", satisfied.selected.name)
        assertEquals(3, satisfied.charsetSize)
        assertEquals(3, satisfied.coveredCount)
        assertEquals(1f, satisfied.coverageRate, 0f)
        assertTrue(satisfied.missingCodepoints.isEmpty())
    }

    @Test
    fun `charset dedup counts repeated char once`() {
        val state = FontGlyphCoverageJudger.judge(
            "aaaa",
            listOf(candidate("latin", 0x0061)),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        val satisfied = state as FontGlyphCoverageState.Satisfied
        assertEquals(1, satisfied.charsetSize)
        assertEquals(1, satisfied.coveredCount)
    }

    @Test
    fun `whitespace excluded from denominator`() {
        val state = FontGlyphCoverageJudger.judge(
            "a b",
            listOf(candidate("latin", 0x0061, 0x0062)),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        val satisfied = state as FontGlyphCoverageState.Satisfied
        assertEquals(2, satisfied.charsetSize)
        assertEquals(2, satisfied.coveredCount)
    }

    @Test
    fun `surrogate pair counted as one codepoint`() {
        val state = FontGlyphCoverageJudger.judge(
            textOf(0x1F44D),
            listOf(candidate("emoji", 0x1F44D)),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        val satisfied = state as FontGlyphCoverageState.Satisfied
        assertEquals(1, satisfied.charsetSize)
        assertEquals(1, satisfied.coveredCount)
    }

    @Test
    fun `coverage exactly at threshold satisfied`() {
        val charset = IntRange(0, 199).map { 0x4E00 + it }
        val covered = charset.take(199)

        val state = FontGlyphCoverageJudger.judge(
            buildString { charset.forEach { appendCodePoint(it) } },
            listOf(candidate("song", *covered.toIntArray())),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        val satisfied = state as FontGlyphCoverageState.Satisfied
        assertEquals(200, satisfied.charsetSize)
        assertEquals(199, satisfied.coveredCount)
        assertEquals(1, satisfied.missingCodepoints.size)
        assertEquals(0.995f, satisfied.coverageRate, 1e-6f)
    }

    @Test
    fun `tie break selects lexicographic name`() {
        val state = FontGlyphCoverageJudger.judge(
            "一",
            listOf(
                candidate("b-song", 0x4E00),
                candidate("a-song", 0x4E00),
            ),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        assertEquals("a-song", (state as FontGlyphCoverageState.Satisfied).selected.name)
    }

    @Test
    fun `best candidate chosen despite input order`() {
        val state = FontGlyphCoverageJudger.judge(
            "ab",
            listOf(
                candidate("partial", 0x0061),
                candidate("full", 0x0061, 0x0062),
            ),
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        assertEquals("full", (state as FontGlyphCoverageState.Satisfied).selected.name)
    }

    @Test
    fun `reports follow input order`() {
        val state = FontGlyphCoverageJudger.judge(
            "ab",
            listOf(
                candidate("partial", 0x0061),
                candidate("full", 0x0061, 0x0062),
            ),
        )

        val reports = when (state) {
            is FontGlyphCoverageState.Satisfied -> state.reports
            is FontGlyphCoverageState.NeedsFallback -> state.reports
            else -> emptyList()
        }
        assertEquals(2, reports.size)
        assertEquals("partial", reports[0].candidateName)
        assertEquals("full", reports[1].candidateName)
    }

    // ---------- 需回退路径 ----------

    @Test
    fun `below threshold needs fallback`() {
        val charset = IntRange(0, 99).map { 0x4E00 + it }
        val covered = charset.take(50)

        val state = FontGlyphCoverageJudger.judge(
            buildString { charset.forEach { appendCodePoint(it) } },
            listOf(candidate("partial", *covered.toIntArray())),
        )

        assertTrue(state is FontGlyphCoverageState.NeedsFallback)
        val fallback = state as FontGlyphCoverageState.NeedsFallback
        assertEquals(100, fallback.charsetSize)
        assertEquals(50, fallback.coveredCount)
        assertEquals(50, fallback.missingCodepoints.size)
        assertEquals(0.5f, fallback.coverageRate, 1e-6f)
    }

    @Test
    fun `missing codepoints listed in scan order`() {
        val state = FontGlyphCoverageJudger.judge(
            "abz",
            listOf(candidate("latin", 0x0061, 0x0062)),
        )

        assertTrue(state is FontGlyphCoverageState.NeedsFallback)
        val fallback = state as FontGlyphCoverageState.NeedsFallback
        assertEquals(listOf(0x007A), fallback.missingCodepoints)
    }

    @Test
    fun `missing rate complements coverage`() {
        val state = FontGlyphCoverageJudger.judge(
            "ab",
            listOf(candidate("partial", 0x0061)),
        )

        val fallback = state as FontGlyphCoverageState.NeedsFallback
        assertEquals(
            1f - fallback.coverageRate,
            fallback.missingRate,
            1e-6f,
        )
    }

    @Test
    fun `repeat judgment deterministic`() {
        val text = "ab字"
        val candidates = listOf(
            candidate("partial", 0x0061),
            candidate("full", 0x0061, 0x0062, 0x5B57),
        )

        val first = FontGlyphCoverageJudger.judge(text, candidates)
        val second = FontGlyphCoverageJudger.judge(text, candidates)

        val firstSelected = (first as FontGlyphCoverageState.Satisfied).selected.name
        val secondSelected = (second as FontGlyphCoverageState.Satisfied).selected.name
        assertEquals(firstSelected, secondSelected)
        assertEquals(
            (first as FontGlyphCoverageState.Satisfied).coveredCount,
            (second as FontGlyphCoverageState.Satisfied).coveredCount,
        )
    }

    @Test
    fun `custom threshold satisfied at relaxed gate`() {
        val charset = IntRange(0, 99).map { 0x4E00 + it }
        val covered = charset.take(50)

        val state = FontGlyphCoverageJudger.judge(
            buildString { charset.forEach { appendCodePoint(it) } },
            listOf(candidate("half", *covered.toIntArray())),
            threshold = 0.5f,
        )

        assertTrue(state is FontGlyphCoverageState.Satisfied)
        val satisfied = state as FontGlyphCoverageState.Satisfied
        assertEquals(50, satisfied.coveredCount)
    }
}
