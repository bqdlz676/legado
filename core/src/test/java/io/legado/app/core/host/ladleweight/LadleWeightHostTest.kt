package io.legado.app.core.host.ladleweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ladleweight 测试：分段得分边界、两套权重合成、TopK 截断与同分排序、
 * 贡献分解占比、非法入参回落零分、幂等与空态。
 */
class LadleWeightHostTest {

    private val host = LadleWeightHost()
    private val stats = LadleWeightStats()

    @Test
    fun `容量段九十九点九毫升归低档`() {
        assertEquals(LadleWeightSegment.SCORE_LOW, host.capacitySegmentScore(99.9), 1e-9)
    }

    @Test
    fun `容量段一百毫升归中档`() {
        assertEquals(LadleWeightSegment.SCORE_MID, host.capacitySegmentScore(100.0), 1e-9)
    }

    @Test
    fun `容量段五百毫升归高档`() {
        assertEquals(LadleWeightSegment.SCORE_HIGH, host.capacitySegmentScore(500.0), 1e-9)
    }

    @Test
    fun `容量段一千毫升归满档`() {
        assertEquals(LadleWeightSegment.SCORE_FULL, host.capacitySegmentScore(1000.0), 1e-9)
    }

    @Test
    fun `负容量回落零分`() {
        assertEquals(LadleWeightSegment.SCORE_ZERO, host.capacitySegmentScore(-20.0), 1e-9)
    }

    @Test
    fun `度数四度归浆段得分`() {
        assertEquals(LadleWeightSegment.DEG_JIANG, host.degreeSegmentScore(4.0), 1e-9)
    }

    @Test
    fun `度数十度归酤段得分`() {
        assertEquals(LadleWeightSegment.DEG_GU, host.degreeSegmentScore(10.0), 1e-9)
    }

    @Test
    fun `度数十八度归醇段得分`() {
        assertEquals(LadleWeightSegment.DEG_CHUN, host.degreeSegmentScore(18.0), 1e-9)
    }

    @Test
    fun `度数二十八度归酎段得分`() {
        assertEquals(LadleWeightSegment.DEG_ZHOU, host.degreeSegmentScore(28.0), 1e-9)
    }

    @Test
    fun `NaN 度数回落零分`() {
        assertEquals(LadleWeightSegment.SCORE_ZERO, host.degreeSegmentScore(Double.NaN), 1e-9)
    }

    @Test
    fun `均衡方案总分两段各半`() {
        val sample = LadleWeightSample("a", 1000.0, 28.0)
        val score = host.score(sample, LadleWeightScheme.BALANCED)
        assertEquals(1.0, score, 1e-9)
    }

    @Test
    fun `酒度优先方案按三七合成`() {
        val sample = LadleWeightSample("a", 1000.0, 28.0)
        val score = host.score(sample, LadleWeightScheme.DEGREE_FIRST)
        assertEquals(1.0, score, 1e-9)
    }

    @Test
    fun `排序按总分降序`() {
        val samples = listOf(
            LadleWeightSample("low", 100.0, 3.0),
            LadleWeightSample("high", 1000.0, 30.0),
            LadleWeightSample("mid", 500.0, 12.0)
        )
        val ranked = host.rank(samples, 3, LadleWeightScheme.BALANCED)
        assertEquals("high", ranked[0].id)
        assertEquals("low", ranked[2].id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val samples = listOf(
            LadleWeightSample("a", 1000.0, 30.0),
            LadleWeightSample("b", 500.0, 12.0),
            LadleWeightSample("c", 100.0, 3.0)
        )
        assertEquals(2, host.rank(samples, 2, LadleWeightScheme.BALANCED).size)
    }

    @Test
    fun `K 大于样本数返回全部`() {
        val samples = listOf(LadleWeightSample("a", 1000.0, 30.0))
        assertEquals(1, host.rank(samples, 50, LadleWeightScheme.BALANCED).size)
    }

    @Test
    fun `K 小于一按一处理`() {
        val samples = listOf(
            LadleWeightSample("a", 1000.0, 30.0),
            LadleWeightSample("b", 100.0, 3.0)
        )
        assertEquals(1, host.rank(samples, 0, LadleWeightScheme.BALANCED).size)
    }

    @Test
    fun `空样本列表返回空排序`() {
        assertTrue(host.rank(emptyList(), 3, LadleWeightScheme.BALANCED).isEmpty())
    }

    @Test
    fun `同分按编号升序保证稳定`() {
        val samples = listOf(
            LadleWeightSample("b", 1000.0, 28.0),
            LadleWeightSample("a", 1000.0, 28.0)
        )
        val ranked = host.rank(samples, 2, LadleWeightScheme.BALANCED)
        assertEquals("a", ranked[0].id)
        assertEquals("b", ranked[1].id)
    }

    @Test
    fun `非零样本两段占比之和为一`() {
        val sample = LadleWeightSample("a", 500.0, 18.0)
        val ranked = host.decompose(sample, LadleWeightScheme.BALANCED)
        assertEquals(1.0, ranked.capShare + ranked.degShare, 1e-9)
    }

    @Test
    fun `零分样本占比回落零`() {
        val sample = LadleWeightSample("x", -10.0, Double.NaN)
        val ranked = host.decompose(sample, LadleWeightScheme.BALANCED)
        assertEquals(0.0, ranked.capShare, 1e-9)
        assertEquals(0.0, ranked.degShare, 1e-9)
    }

    @Test
    fun `空样本平均分为零`() {
        assertEquals(0.0, stats.averageScore(emptyList(), LadleWeightScheme.BALANCED, host), 1e-9)
    }

    @Test
    fun `零分样本可被计数`() {
        val samples = listOf(
            LadleWeightSample("bad", -1.0, Double.NaN),
            LadleWeightSample("good", 1000.0, 28.0)
        )
        assertEquals(1, stats.countZeroScore(samples, LadleWeightScheme.BALANCED, host))
    }

    @Test
    fun `方案名未知回落均衡方案`() {
        assertEquals(LadleWeightScheme.BALANCED, LadleWeightScheme.fromName("unknown"))
    }

    @Test
    fun `空样本整体容量占比回落零点五`() {
        assertEquals(0.5, stats.overallCapacityShare(emptyList(), LadleWeightScheme.BALANCED, host), 1e-9)
    }
}
