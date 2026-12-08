package io.legado.app.core.host.presspowderstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分阶 Host 单测：五阶落定、边界归属、非法入参、幂等、空态逐案覆盖。 */
class PressPowderStepHostTest {

    private val host = PressPowderStepHost()
    private val stats = PressPowderStepStats()

    @Test
    fun `铺灰阶落定`() {
        val r = host.resolve(10.0)
        assertTrue(r.ok)
        assertEquals(PowderStage.SPREAD, r.stage)
    }

    @Test
    fun `置模阶落定`() {
        val r = host.resolve(30.0)
        assertEquals(PowderStage.SET, r.stage)
    }

    @Test
    fun `填粉阶落定`() {
        val r = host.resolve(55.0)
        assertEquals(PowderStage.FILL, r.stage)
    }

    @Test
    fun `压实阶落定`() {
        val r = host.resolve(80.0)
        assertEquals(PowderStage.PACK, r.stage)
    }

    @Test
    fun `起模阶落定`() {
        val r = host.resolve(95.0)
        assertEquals(PowderStage.LIFT, r.stage)
    }

    @Test
    fun `边界二十归置模阶闭左`() {
        val r = host.resolve(20.0)
        assertEquals(PowderStage.SET, r.stage)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界四十五归填粉阶闭左`() {
        val r = host.resolve(45.0)
        assertEquals(PowderStage.FILL, r.stage)
    }

    @Test
    fun `边界七十归压实阶闭左`() {
        val r = host.resolve(70.0)
        assertEquals(PowderStage.PACK, r.stage)
    }

    @Test
    fun `边界九十归起模阶闭右`() {
        val r = host.resolve(90.0)
        assertEquals(PowderStage.LIFT, r.stage)
    }

    @Test
    fun `力度为 NaN 判非有限值`() {
        val r = host.resolve(Double.NaN)
        assertFalse(r.ok)
        assertEquals(StepError.ERR_NONFINITE, r.errorCode)
    }

    @Test
    fun `力度为无穷大判非有限值`() {
        val r = host.resolve(Double.POSITIVE_INFINITY)
        assertEquals(StepError.ERR_NONFINITE, r.errorCode)
    }

    @Test
    fun `力度负一判量程越界`() {
        val r = host.resolve(-1.0)
        assertEquals(StepError.ERR_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `力度超一百判量程越界`() {
        val r = host.resolve(101.0)
        assertEquals(StepError.ERR_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `同一力度两次落阶幂等`() {
        val a = host.resolve(55.0)
        val b = host.resolve(55.0)
        assertEquals(a.stage, b.stage)
        assertEquals(a.bandLabel, b.bandLabel)
    }

    @Test
    fun `工序推进铺灰到置模`() {
        assertEquals(PowderStage.SET, host.advance(PowderStage.SPREAD))
    }

    @Test
    fun `起模阶推进后原地停留`() {
        assertEquals(PowderStage.LIFT, host.advance(PowderStage.LIFT))
    }

    @Test
    fun `力度区间与工序定义一致`() {
        val band = host.bandOf(PowderStage.PACK)
        assertEquals(70.0, band.first, 1e-9)
        assertEquals(90.0, band.second, 1e-9)
    }

    @Test
    fun `空样本统计全零`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.averageForce, 1e-12)
        assertEquals(0, s.boundaryHits)
    }

    @Test
    fun `工序计数与占比正确`() {
        val rs = host.resolveAll(listOf(10.0, 30.0, 30.0, 95.0))
        assertEquals(2, host.countStage(rs, PowderStage.SET))
        assertEquals(0.5, stats.shareOf(rs, PowderStage.SET), 1e-9)
    }

    @Test
    fun `失败条目不进入平均力度`() {
        val rs = host.resolveAll(listOf(50.0, Double.NaN, -3.0))
        assertEquals(50.0, stats.averageForce(rs), 1e-9)
    }

    @Test
    fun `批量落阶顺序与输入一致`() {
        val rs = host.resolveAll(listOf(10.0, 95.0))
        assertEquals(PowderStage.SPREAD, rs[0].stage)
        assertEquals(PowderStage.LIFT, rs[1].stage)
    }

    @Test
    fun `force at lower bound zero stays valid`() {
        val r = host.resolve(0.0)
        assertTrue(r.ok)
        assertEquals(PowderStage.SPREAD, r.stage)
    }

    @Test
    fun `force at upper bound hundred stays valid`() {
        val r = host.resolve(100.0)
        assertTrue(r.ok)
        assertEquals(PowderStage.LIFT, r.stage)
    }
}
