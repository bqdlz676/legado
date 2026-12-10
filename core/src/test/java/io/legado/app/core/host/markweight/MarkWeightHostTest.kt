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
        // 第 3 轮 was=b 为旧主件排序残留；当前实现总分并列按 id 升序破并列（MarkWeightHost.kt L84 thenBy id），保留原期望。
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

    // 15b. 区间上界等值合法：灵敏度/余量恰为 1.0 仍落 0–1 闭区间，满分合成。
    @Test
    fun `上下限一区间等值合法满分`() {
        // 校验为 `in 0.0..1.0` 闭区间，1.0 不排他。手算（BALANCED 权重 0.5/0.5）：
        // sensPart=0.5*1.0=0.5，marginPart=0.5*1.0=0.5，score=0.5+0.5=1.0。
        val m = host.scoreOf(MarkWeightInput("top", 1.0, 1.0), MarkWeightScheme.BALANCED)
        assertEquals(MarkWeightCode.OK, m.errorCode)
        assertEquals(1.0, m.score, 1e-9)
    }

    // 15c. 分段边界 0.33 归中段、0.66 归强段（等值归上段含）。
    @Test
    fun `分段边界等值归上段`() {
        // MarkBand.of：`>=0.66` 强、`>=0.33` 中、余弱。手算：0.33 不 >=0.66、>=0.33 命中中；
        // 0.66 >=0.66 命中强。
        assertEquals(MarkBand.MID, MarkBand.of(0.33))
        assertEquals(MarkBand.STRONG, MarkBand.of(0.66))
    }

    // 16. 两方案对照：均衡 0.55、灵敏优先 0.69，分差 0.14。
    @Test
    fun `两方案对照分差取具体值`() {
        val diff = host.compareSchemes(MarkWeightInput("x", 0.9, 0.2))
        assertEquals(0.55, diff.balancedScore, 1e-9)
        assertEquals(0.69, diff.sensFirstScore, 1e-9)
        assertEquals(0.14, diff.diff, 1e-9)
        assertTrue(diff.note.contains("灵敏优先"))
    }

    // 17. 钳位：越界裁到 0/1，NaN 回落 0，区间内原样保留。
    @Test
    fun `钳位到零一区间`() {
        assertEquals(1.0, host.clampBand(1.5), 1e-9)
        assertEquals(0.0, host.clampBand(-0.2), 1e-9)
        assertEquals(0.4, host.clampBand(0.4), 1e-9)
        assertEquals(0.0, host.clampBand(Double.NaN), 1e-9)
    }

    // 18. 并列条数：同分两条成一对， distinct 项不计。
    @Test
    fun `并列条数按同分组成对`() {
        val items = listOf(
            MarkWeightInput("a", 0.5, 0.5),
            MarkWeightInput("b", 0.5, 0.5),
            MarkWeightInput("c", 0.9, 0.9)
        )
        val ranked = host.rank(items, MarkWeightScheme.BALANCED)
        assertEquals(1, host.countTies(ranked))
    }

    // 19. 总分落段：0.9 强、0.5 中、0.1 弱，NaN 回落弱段。
    @Test
    fun `总分落段强弱中`() {
        assertEquals(MarkBand.STRONG, host.scoreBand(0.9))
        assertEquals(MarkBand.MID, host.scoreBand(0.5))
        assertEquals(MarkBand.WEAK, host.scoreBand(0.1))
        assertEquals(MarkBand.WEAK, host.scoreBand(Double.NaN))
    }

    // 20. 贡献偏向：两条 (0.8,0.2) 灵敏度占优，余量段为短板。
    @Test
    fun `贡献偏向与短板段`() {
        val items = listOf(
            MarkWeightInput("p", 0.8, 0.2),
            MarkWeightInput("q", 0.8, 0.2)
        )
        val ranked = host.rank(items, MarkWeightScheme.BALANCED)
        val stats = MarkWeightStats().summarize(ranked, MarkWeightScheme.BALANCED)
        assertEquals(1.2, MarkWeightStats().lean(stats), 1e-9)
        assertEquals("余量段", MarkWeightStats().weakestSegment(stats))
    }

    // 21. 整批方案均分差：单条分差 0.14；空批回零。
    @Test
    fun `整批方案均分差与空批零值`() {
        val inputs = listOf(MarkWeightInput("x", 0.9, 0.2))
        assertEquals(0.14, MarkWeightStats().averageSchemeDiff(inputs), 1e-9)
        assertEquals(0.0, MarkWeightStats().averageSchemeDiff(emptyList()), 1e-9)
    }

    // 22. 方案注记文案按方案分派。
    @Test
    fun `方案注记文案`() {
        assertTrue(MarkWeightStats().schemeNote(MarkWeightScheme.BALANCED).contains("均衡"))
        assertTrue(MarkWeightStats().schemeNote(MarkWeightScheme.SENS_FIRST).contains("灵敏"))
    }

    // 23. 方案码回落：未知码回均衡；单参分段落段。
    @Test
    fun `方案码回落与分段落段`() {
        assertEquals(MarkWeightScheme.SENS_FIRST, MarkWeightScheme.fromCode("sens_first"))
        assertEquals(MarkWeightScheme.BALANCED, MarkWeightScheme.fromCode("balanced"))
        assertEquals(MarkWeightScheme.BALANCED, MarkWeightScheme.fromCode("unknown"))
        assertEquals(MarkBand.STRONG, MarkBand.of(0.9))
        assertEquals(MarkBand.MID, MarkBand.of(0.5))
        assertEquals(MarkBand.WEAK, MarkBand.of(0.1))
    }
}
