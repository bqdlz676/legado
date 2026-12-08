package io.legado.app.core.host.diziweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笛音排序宿主测试：覆盖三套权重、TopK 截短、非法入参、平分次序、幂等、空态。
 * 贡献分解口径：占比按分量除以总分；单方案下另一套分量为 0。
 */
class DiziWeightHostTest {

    private fun host() = DiziWeightHost()

    private fun candidates() = listOf(
        VoiceCandidate(index = 1, order = 1, loudness = 0.4),
        VoiceCandidate(index = 2, order = 2, loudness = 0.8),
        VoiceCandidate(index = 3, order = 3, loudness = 1.2)
    )

    @Test
    fun `序权优先时首弦居首`() {
        val result = host().rank(candidates(), 3, WeightScheme.ORDER_FIRST)
        assertTrue(result.ok)
        assertEquals(1, result.topK.first().index)
    }

    @Test
    fun `强权优先时最响居首`() {
        val result = host().rank(candidates(), 3, WeightScheme.LOUDNESS_FIRST)
        assertEquals(3, result.topK.first().index)
    }

    @Test
    fun `混合方案产出有限分数`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        assertTrue(result.voices.all { it.score >= 0.0 })
    }

    @Test
    fun `TopK 截短到指定条数`() {
        val result = host().rank(candidates(), 2, WeightScheme.BLENDED)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `K 大于候选数取全部`() {
        val result = host().rank(candidates(), 10, WeightScheme.BLENDED)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `K 非正取全部`() {
        val result = host().rank(candidates(), 0, WeightScheme.BLENDED)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `空候选返回空错误码`() {
        val result = host().rank(emptyList(), 3)
        assertTrue(!result.ok)
        assertEquals(DiziWeightHost.ERROR_EMPTY, result.errorCode)
    }

    @Test
    fun `弦序非正返回序错误码`() {
        val bad = listOf(VoiceCandidate(1, 0, 1.0))
        val result = host().rank(bad, 3)
        assertEquals(DiziWeightHost.ERROR_ORDER_INVALID, result.errorCode)
    }

    @Test
    fun `音强为负返回音强错误码`() {
        val bad = listOf(VoiceCandidate(1, 1, -0.5))
        val result = host().rank(bad, 3)
        assertEquals(DiziWeightHost.ERROR_LOUDNESS_INVALID, result.errorCode)
    }

    @Test
    fun `音强 NaN 返回音强错误码`() {
        val bad = listOf(VoiceCandidate(1, 1, Double.NaN))
        val result = host().rank(bad, 3)
        assertEquals(DiziWeightHost.ERROR_LOUDNESS_INVALID, result.errorCode)
    }

    @Test
    fun `编号重复返回重复错误码`() {
        val bad = listOf(VoiceCandidate(1, 1, 0.5), VoiceCandidate(1, 2, 0.8))
        val result = host().rank(bad, 3)
        assertEquals(DiziWeightHost.ERROR_DUPLICATE_INDEX, result.errorCode)
    }

    @Test
    fun `同输入两次排序次序一致幂等`() {
        val first = host().rank(candidates(), 3, WeightScheme.BLENDED)
        val second = host().rank(candidates(), 3, WeightScheme.BLENDED)
        assertEquals(first.voices.map { it.index }, second.voices.map { it.index })
    }

    @Test
    fun `平分按弦序升序排列`() {
        val tied = listOf(
            VoiceCandidate(index = 2, order = 2, loudness = 1.0),
            VoiceCandidate(index = 1, order = 2, loudness = 1.0)
        )
        val result = host().rank(tied, 2, WeightScheme.ORDER_FIRST)
        assertEquals(1, result.voices.first().index)
    }

    @Test
    fun `混合方案两套贡献占比互补`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        val voice = result.voices.first()
        assertEquals(1.0, voice.orderShare + voice.loudnessShare, 1e-9)
    }

    @Test
    fun `序权方案强权贡献为零`() {
        val result = host().rank(candidates(), 3, WeightScheme.ORDER_FIRST)
        assertTrue(result.voices.all { it.loudnessShare == 0.0 })
    }

    @Test
    fun `名次查询返回一进位`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        assertNotNull(host().rankOf(result, 1))
        assertNull(host().rankOf(result, 99))
    }

    @Test
    fun `并列候选可被挑出`() {
        val tied = listOf(
            VoiceCandidate(index = 1, order = 2, loudness = 1.0),
            VoiceCandidate(index = 2, order = 2, loudness = 1.0)
        )
        val result = host().rank(tied, 2, WeightScheme.ORDER_FIRST)
        assertEquals(2, host().tiedVoices(result).size)
    }

    @Test
    fun `统计最高分有限`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        val stats = DiziWeightStats().summarize(result, candidates().size)
        assertTrue(stats.maxScore >= 0.0)
        assertEquals(3, stats.rankedCount)
    }

    @Test
    fun `三套方案分别出结果`() {
        val split = host().splitByScheme(candidates(), 3)
        assertEquals(3, split.size)
        assertTrue(split.values.all { it.ok })
    }

    @Test
    fun `非法入参全程不抛异常`() {
        var crashed = false
        try {
            host().rank(emptyList(), 1)
            host().rank(listOf(VoiceCandidate(1, -1, Double.NaN)), 2)
        } catch (_: Throwable) {
            crashed = true
        }
        assertTrue(!crashed)
    }

    @Test
    fun `topKOf 在原结果上重截不重算权重`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        assertEquals(2, host().topKOf(result, 2).size)
        assertEquals(3, host().topKOf(result, 0).size)
        assertEquals(3, host().topKOf(result, 10).size)
    }

    @Test
    fun `混合公式按半量折算两分量`() {
        assertEquals(0.5, host().blendedScore(0.8, 0.2), 1e-9)
    }

    @Test
    fun `按名次取候选越界返回 null`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        assertEquals(1, host().scoreAt(result, 1)!!.index)
        assertNull(host().scoreAt(result, 0))
        assertNull(host().scoreAt(result, 99))
    }

    @Test
    fun `中位数奇数取中位项空结果返回 null`() {
        val ordered = host().rank(candidates(), 3, WeightScheme.ORDER_FIRST)
        assertEquals(0.272727, host().medianScore(ordered)!!, 1e-6)
        assertNull(host().medianScore(host().rank(emptyList(), 3)))
    }

    @Test
    fun `统计贡献分解分数区间与错误码短名`() {
        val result = host().rank(candidates(), 3, WeightScheme.BLENDED)
        val stats = DiziWeightStats()
        // 序权/强权两套份额互补为一（DiziWeightHost:38-39），合计 1.0
        val contrib = requireNotNull(stats.contributionOf(result, 1)) { "贡献分解应在场" }
        assertEquals(1.0, contrib.first + contrib.second, 1e-9)
        assertTrue(stats.scoreRange(result) > 0.0)
        assertEquals("空候选", stats.labelOf(DiziWeightHost.ERROR_EMPTY))
        assertEquals(1.0, stats.topKShare(result), 1e-9)
    }
}
