package io.legado.app.core.fontfallback.chain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 回退链构建/裁剪/兜底测试：覆盖字重差排序、同差 priority、name 兜底全序、limit 不裁、空链兜底。
class FontChainBuilderTest {

    private fun font(name: String, weight: Int, priority: Int) =
        FontCandidate(name = name, weight = weight, priority = priority, coverage = emptySet())

    @Test
    fun build_ordersByWeightDiff() {
        // 目标 400：差 0 的在前，其余按差值绝对值升序。
        val candidates = listOf(
            font("heavy", 700, 1),
            font("regular", 400, 1),
            font("light", 300, 1)
        )
        val chain = FontChainBuilder.build(candidates, 400)
        assertEquals("regular", chain[0].name)
        assertEquals("light", chain[1].name)  // |300-400|=100
        assertEquals("heavy", chain[2].name)  // |700-400|=300
    }

    @Test
    fun build_sameWeightDiff_sortsByPriority() {
        // 同为差 100：priority 小的优先。
        val candidates = listOf(
            font("b", 500, 9),
            font("a", 500, 2)
        )
        val chain = FontChainBuilder.build(candidates, 400)
        assertEquals("a", chain[0].name)
        assertEquals(2, chain[0].priority)
        assertEquals("b", chain[1].name)
    }

    @Test
    fun build_tieBreaker_nameFullOrder() {
        // 同字重差、同 priority：按 name 字典序兜底，形成全序。
        val candidates = listOf(
            font("zen", 400, 1),
            font("apple", 400, 1),
            font("mango", 400, 1)
        )
        val chain = FontChainBuilder.build(candidates, 400)
        assertEquals("apple", chain[0].name)
        assertEquals("mango", chain[1].name)
        assertEquals("zen", chain[2].name)
    }

    @Test
    fun limit_zeroOrNegative_doesNotTrim() {
        val chain = listOf(font("a", 400, 1), font("b", 400, 2), font("c", 400, 3))
        assertEquals(3, FontChainTrim.limit(chain, 0).size)
        assertEquals(3, FontChainTrim.limit(chain, -5).size)
        assertEquals(chain, FontChainTrim.limit(chain, 0))
    }

    @Test
    fun limit_positive_truncates() {
        val chain = listOf(font("a", 400, 1), font("b", 400, 2), font("c", 400, 3))
        val trimmed = FontChainTrim.limit(chain, 2)
        assertEquals(2, trimmed.size)
        assertEquals("a", trimmed[0].name)
    }

    @Test
    fun ensureNonEmpty_empty_returnsSystemDefault() {
        val result = FontChainFallback.ensureNonEmpty(emptyList())
        assertEquals(1, result.size)
        assertEquals("system-default", result[0].name)
    }

    @Test
    fun ensureNonEmpty_nonEmpty_preserved() {
        val chain = listOf(font("a", 400, 1))
        assertEquals(chain, FontChainFallback.ensureNonEmpty(chain))
        assertTrue(FontChainFallback.ensureNonEmpty(chain).isNotEmpty())
    }
}
