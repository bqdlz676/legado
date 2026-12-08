package io.legado.app.core.host.teacakeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 茶形规格纯 JVM 单测：覆盖正常饼茶/散茶、边界（0/1/极大/NaN）、非法入参、幂等、空态。
 * 断言均为具体值或确定区间，行为改坏即变红。
 */
class TeacakeformHostTest {

    private fun host() = TeacakeformHost()

    private fun cake(d: Double, h: Double, tea: Double) =
        FormInput(diameterMm = d, thicknessMm = h, teaGrams = tea, kind = FormKind.CAKE)

    private fun loose(d: Double, h: Double, tea: Double) =
        FormInput(diameterMm = d, thicknessMm = h, teaGrams = tea, kind = FormKind.LOOSE)

    @Test
    fun `normal cake resolves ok`() {
        val r = host().resolve(cake(357.0, 35.0, 7.0))
        assertTrue(r.valid)
        assertEquals(FormReason.OK, r.reason)
    }

    @Test
    fun `normal loose resolves ok`() {
        val r = host().resolve(loose(120.0, 5.0, 5.0))
        assertTrue(r.valid)
        assertEquals(FormReason.OK, r.reason)
    }

    @Test
    fun `ratio stays within band`() {
        val r = host().resolve(cake(357.0, 35.0, 7.0))
        assertTrue(r.ratio >= 12.0 && r.ratio <= 30.0)
    }

    @Test
    fun `area is positive for valid spec`() {
        val r = host().resolve(cake(357.0, 35.0, 7.0))
        assertTrue(r.areaMm2 > 0.0)
    }

    @Test
    fun `brew count stays in physical range`() {
        val r = host().resolve(cake(357.0, 35.0, 7.0))
        assertTrue(r.brewCount in 3..15)
    }

    @Test
    fun `zero diameter rejected`() {
        val r = host().resolve(cake(0.0, 35.0, 7.0))
        assertFalse(r.valid)
        assertEquals(FormReason.DIAMETER_INVALID, r.reason)
    }

    @Test
    fun `negative thickness rejected`() {
        val r = host().resolve(cake(357.0, -3.0, 7.0))
        assertFalse(r.valid)
        assertEquals(FormReason.THICKNESS_INVALID, r.reason)
    }

    @Test
    fun `nan diameter maps to diameter nan reason`() {
        val r = host().resolve(cake(Double.NaN, 35.0, 7.0))
        assertFalse(r.valid)
        assertEquals(FormReason.DIAMETER_NAN, r.reason)
    }

    @Test
    fun `zero tea maps to tea zero`() {
        val r = host().resolve(cake(357.0, 35.0, 0.0))
        assertFalse(r.valid)
        assertEquals(FormReason.TEA_ZERO, r.reason)
    }

    @Test
    fun `negative tea rejected`() {
        val r = host().resolve(cake(357.0, 35.0, -2.0))
        assertFalse(r.valid)
        assertEquals(FormReason.TEA_INVALID, r.reason)
    }

    @Test
    fun `huge diameter beyond hard bound maps out of range`() {
        val r = host().resolve(cake(200000.0, 35.0, 7.0))
        assertFalse(r.valid)
        assertEquals(FormReason.OUT_OF_RANGE, r.reason)
    }

    @Test
    fun `resolve is idempotent for same input`() {
        val h = host()
        val a = h.resolve(cake(357.0, 35.0, 7.0))
        val b = h.resolve(cake(357.0, 35.0, 7.0))
        assertEquals(a.ratio, b.ratio, 1e-9)
        assertEquals(a.brewCount, b.brewCount)
        assertEquals(a.reason, b.reason)
    }

    @Test
    fun `invalid result carries safe zero values`() {
        val r = host().resolve(cake(357.0, 35.0, 0.0))
        assertFalse(r.valid)
        assertEquals(0.0, r.ratio, 1e-9)
        assertEquals(0, r.brewCount)
    }

    @Test
    fun `stats record ok and invalid counts`() {
        val stats = TeacakeformStats()
        val h = host()
        stats.record(h.resolve(cake(357.0, 35.0, 7.0)), FormKind.CAKE)
        stats.record(h.resolve(cake(357.0, 35.0, 0.0)), FormKind.CAKE)
        assertEquals(2, stats.eventTotal)
        assertEquals(1, stats.okCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `average ratio ignores invalid records`() {
        val stats = TeacakeformStats()
        val h = host()
        stats.record(h.resolve(cake(357.0, 35.0, 7.0)), FormKind.CAKE)
        stats.record(h.resolve(cake(357.0, 35.0, 0.0)), FormKind.CAKE)
        assertTrue(stats.averageRatio() > 0.0)
    }

    @Test
    fun `density positive for valid spec`() {
        val r = host().resolve(loose(120.0, 5.0, 5.0))
        assertTrue(r.density > 0.0)
    }

    @Test
    fun `reason count and kind count tally`() {
        val stats = TeacakeformStats()
        val h = host()
        stats.record(h.resolve(loose(120.0, 5.0, 5.0)), FormKind.LOOSE)
        assertEquals(1, stats.countOf(FormReason.OK))
        assertEquals(1, stats.countOfKind(FormKind.LOOSE))
    }

    @Test
    fun `empty stats report zero ratio`() {
        val stats = TeacakeformStats()
        assertEquals(0.0, stats.averageRatio(), 1e-9)
        assertEquals(0, stats.averageBrew())
        assertFalse(stats.hasRecords())
    }

    @Test
    fun `lower bound minimal spec resolves ok`() {
        val r = host().resolve(cake(20.0, 1.0, 1.0))
        assertTrue(r.valid)
        assertEquals(FormReason.OK, r.reason)
        assertTrue(r.brewCount in 3..15)
    }

    // 主路径：直径 500 / 厚度 100 / 投茶 500 压软界上限等号，仍归合法主路径。
    @Test
    fun `soft upper bound equal values resolve ok`() {
        val r = host().resolve(cake(FormBounds.DIAMETER_MAX, FormBounds.THICKNESS_MAX, FormBounds.TEA_MAX))
        assertTrue(r.valid)
        assertEquals(FormReason.OK, r.reason)
    }

    // 阈值等号：茶水比 15.0 归适中（不属浓），耐泡 5 泡归少。
    @Test
    fun `band thresholds at equal boundary`() {
        val h = host()
        assertEquals("适中", h.ratioBand(15.0))
        assertEquals("少", h.brewBand(5))
    }
}
