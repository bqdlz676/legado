package io.legado.app.core.host.steepagestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 出汤五阶纯 JVM 单测：覆盖五阶区间、四个边界等值归属、NaN/负值/超界非法、幂等、空态。
 * 边界值归属左闭右开、归高阶，逐条写死断言。
 */
class SteepagestepHostTest {

    private fun host() = SteepagestepHost()

    @Test
    fun `below 75 falls into chu fei`() {
        val r = host().classify(70.0)
        assertTrue(r.valid)
        assertEquals(SteepStage.CHU_FEI, r.stage)
    }

    @Test
    fun `zero celsius falls chu fei`() {
        val r = host().classify(0.0)
        assertTrue(r.valid)
        assertEquals(SteepStage.CHU_FEI, r.stage)
    }

    @Test
    fun `boundary 75 belongs to xie yan`() {
        val r = host().classify(75.0)
        assertTrue(r.valid)
        assertEquals(SteepStage.XIE_YAN, r.stage)
    }

    @Test
    fun `middle of xie yan`() {
        val r = host().classify(80.0)
        assertEquals(SteepStage.XIE_YAN, r.stage)
    }

    @Test
    fun `boundary 85 belongs to yu yan`() {
        val r = host().classify(85.0)
        assertEquals(SteepStage.YU_YAN, r.stage)
    }

    @Test
    fun `middle of yu yan`() {
        val r = host().classify(90.0)
        assertEquals(SteepStage.YU_YAN, r.stage)
    }

    @Test
    fun `boundary 92 belongs to yong quan`() {
        val r = host().classify(92.0)
        assertEquals(SteepStage.YONG_QUAN, r.stage)
    }

    @Test
    fun `middle of yong quan`() {
        val r = host().classify(95.0)
        assertEquals(SteepStage.YONG_QUAN, r.stage)
    }

    @Test
    fun `boundary 98 belongs to teng bo`() {
        val r = host().classify(98.0)
        assertEquals(SteepStage.TENG_BO, r.stage)
    }

    @Test
    fun `rolling boil falls into teng bo`() {
        val r = host().classify(100.0)
        assertEquals(SteepStage.TENG_BO, r.stage)
    }

    @Test
    fun `nan temperature rejected`() {
        val r = host().classify(Double.NaN)
        assertFalse(r.valid)
        assertEquals(StageReason.TEMP_NAN, r.reason)
        assertNull(r.boundary)
    }

    @Test
    fun `negative temperature out of range`() {
        val r = host().classify(-5.0)
        assertFalse(r.valid)
        assertEquals(StageReason.TEMP_OUT_OF_RANGE, r.reason)
    }

    @Test
    fun `temperature above 110 out of range`() {
        val r = host().classify(120.0)
        assertFalse(r.valid)
        assertEquals(StageReason.TEMP_OUT_OF_RANGE, r.reason)
    }

    @Test
    fun `boundary table holds five stages`() {
        assertEquals(5, SteepagestepHost.BOUNDARIES.size)
    }

    @Test
    fun `classify is idempotent`() {
        val h = host()
        val a = h.classify(88.0)
        val b = h.classify(88.0)
        assertEquals(a.stage, b.stage)
        assertEquals(a.tempC, b.tempC, 1e-9)
    }

    @Test
    fun `stats tally stages and valid count`() {
        val stats = SteepagestepStats()
        val h = host()
        stats.record(h.classify(80.0))
        stats.record(h.classify(95.0))
        stats.record(h.classify(Double.NaN))
        assertEquals(3, stats.eventTotal)
        assertEquals(2, stats.okCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.countOf(SteepStage.XIE_YAN))
        assertEquals(1, stats.countOf(SteepStage.YONG_QUAN))
    }

    @Test
    fun `average temperature ignores invalid`() {
        val stats = SteepagestepStats()
        val h = host()
        stats.record(h.classify(80.0))
        stats.record(h.classify(100.0))
        assertEquals(90.0, stats.averageTemp(), 1e-9)
    }

    @Test
    fun `last stage tracks latest valid`() {
        val stats = SteepagestepStats()
        val h = host()
        stats.record(h.classify(70.0))
        stats.record(h.classify(99.0))
        assertEquals(SteepStage.TENG_BO, stats.lastStage)
    }

    @Test
    fun `empty stats report zero average`() {
        val stats = SteepagestepStats()
        assertEquals(0.0, stats.averageTemp(), 1e-9)
        assertFalse(stats.hasRecords())
    }

    // 主路径：物理上限 110.0 等号合法，不判越界，落腾波。
    @Test
    fun `physical max 110 equal accepted as teng bo`() {
        val r = host().classify(110.0)
        assertTrue(r.valid)
        assertEquals(StageReason.OK, r.reason)
        assertEquals(SteepStage.TENG_BO, r.stage)
    }

    // 边界：腾波为最高阶，无下一阶可推进，返回 null。
    @Test
    fun `top stage has no next stage`() {
        assertNull(host().nextStage(SteepStage.TENG_BO))
    }
}
