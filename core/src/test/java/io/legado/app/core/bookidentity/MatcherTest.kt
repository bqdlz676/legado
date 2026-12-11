package io.legado.app.core.bookidentity

import io.legado.app.core.bookidentity.match.CandidateScore
import io.legado.app.core.bookidentity.match.Matcher
import io.legado.app.core.bookidentity.match.MatcherBatch
import io.legado.app.core.bookidentity.match.Threshold
import io.legado.app.core.bookidentity.norm.NormPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 匹配测试：覆盖各命中项加分、总分夹紧、topK 排序与 k=0、阈值接受/拒绝。
 */
class MatcherTest {

    private fun pair(title: String, author: String) = NormPair(title, author)

    @Test
    fun `ISBN 相同加 0 6 分且命中位为真`() {
        val score = Matcher.score(pair("甲", "A"), pair("乙", "B"), "x", "x")
        assertEquals(0.6f, score.score, 1e-6f)
        assertTrue(score.isbnHit)
        assertFalse(score.titleHit)
        assertFalse(score.authorHit)
    }

    @Test
    fun `ISBN 缺失不加分`() {
        val score = Matcher.score(pair("甲", "A"), pair("乙", "B"), null, "x")
        assertFalse(score.isbnHit)
        assertEquals(0f, score.score, 1e-6f)
    }

    @Test
    fun `标题完全相同加 0 35 分`() {
        val score = Matcher.score(pair("同名", "甲"), pair("同名", "乙"), null, null)
        assertEquals(0.35f, score.score, 1e-6f)
        assertTrue(score.titleHit)
    }

    @Test
    fun `标题互相包含加 0 2 分`() {
        val score = Matcher.score(pair("三体", "甲"), pair("三体全集", "乙"), null, null)
        assertEquals(0.2f, score.score, 1e-6f)
        assertTrue(score.titleHit)
    }

    @Test
    fun `作者相同加 0 2 分`() {
        val score = Matcher.score(pair("书A", "鲁迅"), pair("书B", "鲁迅"), null, null)
        assertEquals(0.2f, score.score, 1e-6f)
        assertTrue(score.authorHit)
    }

    @Test
    fun `多证据叠加总分夹紧到 1f`() {
        val score = Matcher.score(pair("同", "鲁"), pair("同", "鲁"), "x", "x")
        assertEquals(1f, score.score, 1e-6f)
    }

    @Test
    fun `完全不同的两本书得零分`() {
        val score = Matcher.score(pair("甲", "a"), pair("乙", "b"), null, null)
        assertEquals(0f, score.score, 1e-6f)
        assertFalse(score.titleHit)
        assertFalse(score.authorHit)
        assertFalse(score.isbnHit)
    }

    @Test
    fun `空标题不触发包含判定`() {
        val score = Matcher.score(pair("", "a"), pair("x", "a"), null, null)
        assertFalse(score.titleHit)
        assertTrue(score.authorHit)
    }

    @Test
    fun `topK 按分数降序返回下标`() {
        val target = pair("三体", "刘慈欣")
        val others = listOf(
            pair("三体全集", "刘慈欣") to null,
            pair("星际穿越", "诺兰") to null,
            pair("三体", "刘慈欣") to "isbn-x"
        )
        val top = MatcherBatch.topK(target, null, others, 2)
        assertEquals(2, top[0].first)
        assertEquals(0, top[1].first)
    }

    @Test
    fun `k 等于 0 返回空列表`() {
        val target = pair("同", "甲")
        val others = listOf(pair("同", "甲") to null)
        assertTrue(MatcherBatch.topK(target, null, others, 0).isEmpty())
    }

    @Test
    fun `k 等于 1 只返回最高分候选`() {
        val target = pair("三体", "刘慈欣")
        val others = listOf(
            pair("三体全集", "刘慈欣") to null,
            pair("三体", "刘慈欣") to "isbn-x"
        )
        val top = MatcherBatch.topK(target, null, others, 1)
        assertEquals(1, top[0].first)
    }

    @Test
    fun `同分按下标升序排列`() {
        val target = pair("同", "甲")
        val others = listOf(pair("同", "甲") to null, pair("同", "甲") to null)
        val top = MatcherBatch.topK(target, null, others, 2)
        assertEquals(0, top[0].first)
        assertEquals(1, top[1].first)
    }

    @Test
    fun `阈值接受高于阈值的分数`() {
        assertTrue(Threshold.accept(CandidateScore(0.85f, false, false, false)))
    }

    @Test
    fun `阈值拒绝低于阈值的分数`() {
        assertFalse(Threshold.accept(CandidateScore(0.5f, false, false, false)))
    }

    @Test
    fun `恰好等于阈值边界时接受`() {
        assertTrue(Threshold.accept(CandidateScore(0.75f, false, false, false)))
    }
}
