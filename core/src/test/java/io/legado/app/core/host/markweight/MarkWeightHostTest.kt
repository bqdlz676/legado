// W1071 双权重排序包 · JUnit4 验收
// 覆盖：两套方案切换、TopK、贡献分解、并列破序、非法入参、幂等、空态统计。
package io.legado.app.core.host.markweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkWeightHostTest {

    private val host = MarkWeightHost()

    // 1. 均衡方案下灵敏度高者排前。
    @Test
    fun balancedRanksSensitiveFirst() {
        val items = listOf(
            MarkWeightInput("a", 0.9, 0.3),
            MarkWeightInput("b", 0.4, 0.8)
        )
        val ranked = host.rank(items, MarkWeightScheme.BALANCED)
        assertEquals("a", ranked.first().id)
    }

    // 2. 同一候选两套方案总分不同：方案切换确实生效。
    @Test
    fun schemeSwitchChangesScore() {
        val input = MarkWeightInput("x", 0.9, 0.2)
        val balanced = host.scoreOf(input, MarkWeightScheme.BALANCED)
        val sensFirst = host.scoreOf(input, MarkWeightScheme.SENS_FIRST)
        assertTrue(sensFirst.score > balanced.score)
    }

    // 3. 灵敏优先方案更偏向高灵敏度候选。
    @Test
    fun sensFirstFavorsSensitivity() {
        val items = listOf(
            MarkWeightInput("lo", 0.3, 0.9),
            MarkWeightInput("hi", 0.9, 0.3)
        )
        val ranked = host.rank(items, MarkWeightScheme.SENS_FIRST)
        assertEquals("hi", ranked.first().id)
    }

    // 4. TopK 截到指定条数。
    @Test
    fun topKTruncates() {
        val items = (1..5).map { MarkWeightInput("n$it", 0.5, 0.5) }
        val ranked = host.rank(items, MarkWeightScheme.BALANCED, topK = 2)
        assertEquals(2, ranked.size)
    }

    // 5. 有效项两段贡献占比之和为 1。
    @Test
    fun sharesSumToUnit() {
        val m = host.scoreOf(MarkWeightInput("x", 0.8, 0.6), MarkWeightScheme.BALANCED)
        assertEquals(1.0, m.sensShare + m.marginShare, 1e-9)
    }

    // 6. 两段占比均非负。
    @Test
    fun sharesAreNonNegative() {
        val m = host.scoreOf(MarkWeightInput("x", 0.8, 0.6), MarkWeightScheme.SENS_FIRST)
        assertTrue(m.sensShare >= 0.0)
        assertTrue(m.marginShare >= 0.0)
    }

    // 7. 总分并列时按 id 升序破并列。
    @Test
    fun tieBrokenById() {
        val items = listOf(
            MarkWeightInput("b", 0.5, 0.5),
            MarkWeightInput("a", 0.5, 0.5)
        )
        val ranked = host.rank(items, MarkWeightScheme.BALANCED)
        assertEquals("a", ranked.first().id)
    }

    // 8. 非法候选被标记错误码，排在有效项之后。
    @Test
    fun invalidCandidateFlagged() {
        val items = listOf(
            MarkWeightInput("bad", 1.5, 0.5),
            MarkWeightInput("good", 0.5, 0.5)
        )
        val ranked = host.rank(items, MarkWeightScheme.BALANCED)
        assertEquals("good", ranked.first().id)
        assertEquals(MarkWeightCode.SENS_INVALID, ranked.last().errorCode)
    }

    // 9. 灵敏度超出 0–1 判非法。
    @Test
    fun sensitivityOutOfRangeInvalid() {
        val m = host.scoreOf(MarkWeightInput("x", 1.2, 0.5), MarkWeightScheme.BALANCED)
        assertEquals(MarkWeightCode.SENS_INVALID, m.errorCode)
    }

    // 10. 余量 NaN 判非法。
    @Test
    fun nanMarginInvalid() {
        val m = host.scoreOf(MarkWeightInput("x", 0.5, Double.NaN), MarkWeightScheme.BALANCED)
        assertEquals(MarkWeightCode.MARGIN_INVALID, m.errorCode)
    }

    // 11. 幂等：同一候选同一方案两次评分一致。
    @Test
    fun scoreIsIdempotent() {
        val input = MarkWeightInput("x", 0.7, 0.4)
        val a = host.scoreOf(input, MarkWeightScheme.BALANCED)
        val b = host.scoreOf(input, MarkWeightScheme.BALANCED)
        assertEquals(a.score, b.score, 1e-9)
        assertEquals(a.sensShare, b.sensShare, 1e-9)
    }

    // 12. 空输入返回空表，不崩。
    @Test
    fun emptyInputReturnsEmpty() {
        val ranked = host.rank(emptyList(), MarkWeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
    }

    // 13. 逐条结果带两段贡献分解。
    @Test
    fun resultCarriesContributionBreakdown() {
        val m = host.scoreOf(MarkWeightInput("x", 0.9, 0.1), MarkWeightScheme.SENS_FIRST)
        assertTrue(m.sensShare > m.marginShare)
        assertTrue(m.note.contains("灵敏度段"))
    }

    // 14. 统计：有效均分、榜首编号与方案码落定。
    @Test
    fun statsSummarize() {
        val items = listOf(
            MarkWeightInput("top", 0.9, 0.8),
            MarkWeightInput("mid", 0.5, 0.5)
        )
        val ranked = host.rank(items, MarkWeightScheme.BALANCED)
        val stats = MarkWeightStats().summarize(ranked, MarkWeightScheme.BALANCED)
        assertEquals(2, stats.total)
        assertEquals("top", stats.topId)
        assertTrue(stats.avgScore > 0.0)
        assertEquals(MarkWeightScheme.BALANCED.code, stats.schemeCode)
    }

    // 15. 零分候选两段占比记零，不除零。
    @Test
    fun zeroScoreSharesAreZero() {
        val m = host.scoreOf(MarkWeightInput("z", 0.0, 0.0), MarkWeightScheme.BALANCED)
        assertEquals(0.0, m.sensShare, 1e-9)
        assertEquals(0.0, m.marginShare, 1e-9)
    }
}
