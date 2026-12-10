package io.legado.app.core.host.pugmillstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 密度五阶单测：覆盖五阶正常值、四条边界归属、0 与 1.0、非法入参、幂等与空态统计。
 */
class PugmillStepHostTest {

    private val host = PugmillStepHost()

    @Test
    fun `疏阶落在区间下部`() {
        val r = host.classify(0.10)
        assertEquals(0, r.code)
        assertEquals(StepTier.SPARSE, r.tier)
    }

    @Test
    fun `松阶落在中段偏下`() {
        val r = host.classify(0.40)
        assertEquals(0, r.code)
        assertEquals(StepTier.LOOSE, r.tier)
    }

    @Test
    fun `匀阶落在中段`() {
        val r = host.classify(0.55)
        assertEquals(0, r.code)
        assertEquals(StepTier.EVEN, r.tier)
    }

    @Test
    fun `密阶落在中段偏上`() {
        val r = host.classify(0.70)
        assertEquals(0, r.code)
        assertEquals(StepTier.DENSE, r.tier)
    }

    @Test
    fun `满阶落在区间上部`() {
        val r = host.classify(0.95)
        assertEquals(0, r.code)
        assertEquals(StepTier.PACKED, r.tier)
    }

    @Test
    fun `边界零点三五归松阶`() {
        // 写死口径：0.35 含于松阶，不归疏阶。
        val r = host.classify(0.35)
        assertEquals(StepTier.LOOSE, r.tier)
        assertTrue(host.inTier(0.35, StepTier.LOOSE))
    }

    @Test
    fun `边界零点五零归匀阶`() {
        val r = host.classify(0.50)
        assertEquals(StepTier.EVEN, r.tier)
        assertTrue(host.inTier(0.50, StepTier.EVEN))
    }

    @Test
    fun `边界零点六五归密阶`() {
        val r = host.classify(0.65)
        assertEquals(StepTier.DENSE, r.tier)
        assertTrue(host.inTier(0.65, StepTier.DENSE))
    }

    @Test
    fun `边界零点八零归满阶`() {
        val r = host.classify(0.80)
        assertEquals(StepTier.PACKED, r.tier)
        assertTrue(host.inTier(0.80, StepTier.PACKED))
    }

    @Test
    fun `密度零归疏阶`() {
        val r = host.classify(0.0)
        assertEquals(StepTier.SPARSE, r.tier)
    }

    @Test
    fun `密度一点零归满阶`() {
        val r = host.classify(1.0)
        assertEquals(StepTier.PACKED, r.tier)
    }

    @Test
    fun `负密度返回一号错误码`() {
        val r = host.classify(-0.2)
        assertEquals(1, r.code)
        assertNull(r.tier)
    }

    @Test
    fun `密度大于一返回二号错误码`() {
        val r = host.classify(1.2)
        assertEquals(2, r.code)
        assertNull(r.tier)
    }

    @Test
    fun `NaN 返回三号错误码不抛异常`() {
        val r = host.classify(Double.NaN)
        assertEquals(3, r.code)
        assertNull(r.tier)
    }

    @Test
    fun `无穷大返回三号错误码`() {
        val r = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(3, r.code)
    }

    @Test
    fun `同一密度两次落阶幂等相等`() {
        assertEquals(host.classify(0.55), host.classify(0.55))
    }

    @Test
    fun `统计空列表各阶为零众数为空`() {
        val stats = PugmillStepStatsCalculator().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.valid)
        assertNull(stats.majority)
    }

    @Test
    fun `统计按阶计数并算占比`() {
        val stats = PugmillStepStatsCalculator().summarize(listOf(0.10, 0.40, 0.55, 0.55, -0.5))
        assertEquals(5, stats.total)
        assertEquals(4, stats.valid)
        assertEquals(1, stats.invalid)
        assertEquals(2, stats.counts.getValue(StepTier.EVEN.key))
        assertEquals(0.5, stats.ratios.getValue(StepTier.EVEN.key), 1e-9)
        assertEquals(StepTier.EVEN.key, stats.majority)
    }
}
