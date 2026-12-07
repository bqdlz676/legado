package io.legado.app.core.host.tengweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序验收：降序 / TopK 截断 / 贡献分解 / 方案切换 / 非法入参 / 幂等逐分支覆盖。 */
class FiberWeightHostTest {

    private fun sampleEntries() = listOf(
        FiberEntry("alpha", 0.8, 0.4),
        FiberEntry("bravo", 0.3, 0.9),
        FiberEntry("charlie", 0.5, 0.5)
    )

    private fun hostWithSamples(): FiberWeightHost {
        val host = FiberWeightHost()
        host.load(sampleEntries())
        return host
    }

    @Test
    fun `排名按总分降序`() {
        val rank = hostWithSamples().rank()
        assertEquals(3, rank.size)
        assertTrue(rank[0].total >= rank[1].total)
        assertTrue(rank[1].total >= rank[2].total)
    }

    @Test
    fun `TopK 条数不超过条目数`() {
        val top = hostWithSamples().topK(2)
        assertEquals(2, top.size)
    }

    @Test
    fun `K 大于总数返回全部条目`() {
        val top = hostWithSamples().topK(10)
        assertEquals(3, top.size)
    }

    @Test
    fun `K 为零返回空列表`() {
        assertTrue(hostWithSamples().topK(0).isEmpty())
    }

    @Test
    fun `贡献分解合计等于两侧得分之和`() {
        val score = hostWithSamples().rank().first()
        assertEquals(score.total, score.densityScore + score.absorbencyScore, 1e-6)
    }

    @Test
    fun `切换权重方案后总分随之改变`() {
        val host = hostWithSamples()
        val balanced = host.rank().first().total
        host.selectScheme(WeightScheme.FIBER_HEAVY)
        val heavy = host.rank().first().total
        assertTrue(balanced != heavy)
    }

    @Test
    fun `纤维偏重方案密度侧占比高于均衡方案`() {
        val balanced = FiberWeightHost()
        balanced.load(listOf(FiberEntry("alpha", 0.8, 0.4)))
        val heavy = FiberWeightHost()
        heavy.selectScheme(WeightScheme.FIBER_HEAVY)
        heavy.load(listOf(FiberEntry("alpha", 0.8, 0.4)))
        assertTrue(heavy.rank().first().densityShare() > balanced.rank().first().densityShare())
    }

    @Test
    fun `空条目列表排名为空不崩`() {
        val host = FiberWeightHost()
        host.load(emptyList())
        assertTrue(host.rank().isEmpty())
    }

    @Test
    fun `密度 NaN 返回密度 NaN 码`() {
        val host = FiberWeightHost()
        val result = host.load(listOf(FiberEntry("x", Double.NaN, 0.5)))
        assertEquals(WeightErrorCode.DENSITY_NAN, result.code)
    }

    @Test
    fun `密度为负返回密度非法码`() {
        val host = FiberWeightHost()
        val result = host.load(listOf(FiberEntry("x", -0.2, 0.5)))
        assertEquals(WeightErrorCode.DENSITY_NEGATIVE, result.code)
    }

    @Test
    fun `吸墨率 NaN 返回吸墨 NaN 码`() {
        val host = FiberWeightHost()
        val result = host.load(listOf(FiberEntry("x", 0.5, Double.NaN)))
        assertEquals(WeightErrorCode.ABSORBENCY_NAN, result.code)
    }

    @Test
    fun `吸墨率为负返回吸墨非法码`() {
        val host = FiberWeightHost()
        val result = host.load(listOf(FiberEntry("x", 0.5, -0.1)))
        assertEquals(WeightErrorCode.ABSORBENCY_NEGATIVE, result.code)
    }

    @Test
    fun `空标识返回标识非法码`() {
        val host = FiberWeightHost()
        val result = host.load(listOf(FiberEntry("  ", 0.5, 0.5)))
        assertEquals(WeightErrorCode.ID_EMPTY, result.code)
    }

    @Test
    fun `同分按标识升序稳定排序`() {
        val host = FiberWeightHost()
        host.load(listOf(FiberEntry("bravo", 0.5, 0.5), FiberEntry("alpha", 0.5, 0.5)))
        assertEquals("alpha", host.rank().first().id)
    }

    @Test
    fun `同一批条目重复排名结果一致即幂等`() {
        val host = hostWithSamples()
        val first = host.rank()
        val second = host.rank()
        assertEquals(first, second)
    }

    @Test
    fun `两套方案权重和均为一`() {
        assertEquals(1.0, WeightScheme.BALANCED.totalWeight(), 1e-6)
        assertEquals(1.0, WeightScheme.FIBER_HEAVY.totalWeight(), 1e-6)
    }

    @Test
    fun `重复标识返回重复码`() {
        val host = FiberWeightHost()
        val result = host.load(listOf(FiberEntry("dup", 0.5, 0.5), FiberEntry("dup", 0.6, 0.6)))
        assertEquals(WeightErrorCode.DUPLICATE_ID, result.code)
    }
}
