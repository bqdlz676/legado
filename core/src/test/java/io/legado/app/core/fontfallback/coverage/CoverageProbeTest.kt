package io.legado.app.core.fontfallback.coverage

import io.legado.app.core.fontfallback.chain.FontCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 字形探测/评分/路由测试：缺字形去重升序、代理对合并、空文本 1f、零覆盖排末尾保留。
class CoverageProbeTest {

    private fun font(name: String, coverage: Set<Int>) =
        FontCandidate(name = name, weight = 400, priority = 1, coverage = coverage)

    @Test
    fun missing_dedupAndAscending() {
        // 字体覆盖 a,b；文本含重复字符与缺失 c,d。
        val f = font("f", setOf(97, 98))
        val missing = CoverageProbe.missing(f, "acbdb")
        assertEquals(listOf(99, 100), missing) // c,d 升序去重
        assertEquals(2, missing.size)
    }

    @Test
    fun missing_surrogatePair_merged() {
        // 😀 U+1F600 为代理对，未覆盖时作为单个补充码点返回，不产生代理半值。
        val f = font("f", emptySet())
        val missing = CoverageProbe.missing(f, "a😀b")
        assertEquals(3, missing.size)
        assertEquals(0x1F600, missing[1])
        assertTrue(missing.contains(0x1F600))
        assertTrue(missing.none { it in 0xD800..0xDFFF })
    }

    @Test
    fun missing_emptyText_returnsEmpty() {
        val f = font("f", emptySet())
        assertTrue(CoverageProbe.missing(f, "").isEmpty())
    }

    @Test
    fun missing_allCovered_returnsEmpty() {
        val f = font("f", setOf(97, 98))
        assertTrue(CoverageProbe.missing(f, "abab").isEmpty())
    }

    @Test
    fun score_emptyText_returnsOne() {
        val f = font("f", emptySet())
        assertEquals(1f, CoverageScore.score(f, ""), 0.0001f)
    }

    @Test
    fun score_partialRatio_inRange() {
        // 4 个码点覆盖 2 个 → 0.5f
        val f = font("f", setOf(97, 98))
        val score = CoverageScore.score(f, "abcd")
        assertEquals(0.5f, score, 0.0001f)
        assertTrue(score in 0f..1f)
    }

    @Test
    fun score_zeroCoverage_isZero() {
        val f = font("f", emptySet())
        assertEquals(0f, CoverageScore.score(f, "abc"), 0.0001f)
    }

    @Test
    fun route_zeroCoverage_keptAtEnd() {
        val good = font("good", setOf(97, 98, 99))
        val zero = font("zero", emptySet())
        val partial = font("partial", setOf(97))
        val chain = listOf(zero, good, partial)
        val names = CoverageRouter.route(chain, "abc")
        assertEquals("good", names[0])
        assertEquals("partial", names[1])
        assertEquals("zero", names[2])
        assertEquals(3, names.size) // 零覆盖不丢弃
    }
}
