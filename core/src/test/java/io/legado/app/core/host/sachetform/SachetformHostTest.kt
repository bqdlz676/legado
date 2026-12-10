package io.legado.app.core.host.sachetform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 香囊形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、统计计数。
 */
class SachetformHostTest {

    private fun host() = SachetformHost()

    @Test
    fun `ready path computes area volume and duration`() {
        val h = host()
        // 100×60 毫米、孔隙率 0.4、香料 12 克：面积双面折算，容积按当量 6 毫米厚。
        val r = h.evaluate(100.0, 60.0, 0.4, 12.0)
        assertTrue(r.resolved)
        assertEquals(SachetformReason.READY, r.reason)
        assertEquals(4800.0, r.breathAreaMm2, 1e-9)
        assertEquals(36000.0, r.fillVolumeMm3, 1e-9)
        assertEquals(77.76, r.durationHours, 1e-9)
    }

    @Test
    fun `length zero returns length invalid`() {
        val r = host().evaluate(0.0, 60.0, 0.4, 12.0)
        assertEquals(SachetformReason.LENGTH_INVALID, r.reason)
        assertFalse(r.resolved)
    }

    @Test
    fun `length negative returns length invalid`() {
        val r = host().evaluate(-5.0, 60.0, 0.4, 12.0)
        assertEquals(SachetformReason.LENGTH_INVALID, r.reason)
    }

    @Test
    fun `width zero returns width invalid`() {
        val r = host().evaluate(100.0, 0.0, 0.4, 12.0)
        assertEquals(SachetformReason.WIDTH_INVALID, r.reason)
    }

    @Test
    fun `porosity high boundary one is accepted`() {
        // 上边界 1.0 属合法区间内，孔隙拉满仍可成立（面积不为零）。
        val r = host().evaluate(100.0, 60.0, 1.0, 12.0)
        assertEquals(SachetformReason.READY, r.reason)
        assertEquals(12000.0, r.breathAreaMm2, 1e-9)
    }

    @Test
    fun `porosity zero collapses area to zero area`() {
        // 下边界 0.0 不算越界，但透气面积为零，落 ZERO_AREA 而非 READY。
        val r = host().evaluate(100.0, 60.0, 0.0, 12.0)
        assertEquals(SachetformReason.ZERO_AREA, r.reason)
        assertEquals(0.0, r.breathAreaMm2, 1e-9)
    }

    @Test
    fun `porosity above one is invalid`() {
        val r = host().evaluate(100.0, 60.0, 1.2, 12.0)
        assertEquals(SachetformReason.POROSITY_INVALID, r.reason)
    }

    @Test
    fun `porosity negative is invalid`() {
        val r = host().evaluate(100.0, 60.0, -0.1, 12.0)
        assertEquals(SachetformReason.POROSITY_INVALID, r.reason)
    }

    @Test
    fun `weight zero is invalid`() {
        val r = host().evaluate(100.0, 60.0, 0.4, 0.0)
        assertEquals(SachetformReason.WEIGHT_INVALID, r.reason)
    }

    @Test
    fun `weight negative is invalid`() {
        val r = host().evaluate(100.0, 60.0, 0.4, -3.0)
        assertEquals(SachetformReason.WEIGHT_INVALID, r.reason)
    }

    @Test
    fun `weight above max is invalid`() {
        val r = host().evaluate(100.0, 60.0, 0.4, 600.0)
        assertEquals(SachetformReason.WEIGHT_INVALID, r.reason)
    }

    @Test
    fun `all nan inputs return nan input`() {
        val r = host().evaluate(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(SachetformReason.NAN_INPUT, r.reason)
    }

    @Test
    fun `single nan among valid inputs still returns nan input`() {
        val r = host().evaluate(100.0, Double.NaN, 0.4, 12.0)
        assertEquals(SachetformReason.NAN_INPUT, r.reason)
    }

    @Test
    fun `max bounds are accepted as ready`() {
        val r = host().evaluate(500.0, 500.0, 1.0, 500.0)
        assertEquals(SachetformReason.READY, r.reason)
        assertTrue(r.breathAreaMm2 > 0.0)
        assertTrue(r.durationHours > 0.0)
    }

    @Test
    fun `double evaluate is idempotent for same inputs`() {
        val h = host()
        val first = h.evaluate(100.0, 60.0, 0.4, 12.0)
        val second = h.evaluate(100.0, 60.0, 0.4, 12.0)
        assertEquals(first, second)
        assertEquals(first, h.state)
    }

    @Test
    fun `stats snapshot separates ready and invalid counts`() {
        val h = host()
        h.evaluate(100.0, 60.0, 0.4, 12.0)
        h.evaluate(0.0, 60.0, 0.4, 12.0)
        h.evaluate(100.0, 60.0, 1.4, 12.0)
        val s = h.stats()
        assertEquals(3, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.lengthInvalidCount)
        assertEquals(1, s.porosityInvalidCount)
        // snapshot 为固定 9 键计数表（eventTotal…zeroAreaCount），键数恒为 9，与事件条数无关。
        assertEquals(9, s.snapshot().size)
    }

    @Test
    fun `extreme inputs never throw and stay deterministic`() {
        val h = host()
        val a = h.evaluate(1e9, 1e9, 0.9, 1e9)
        val b = h.evaluate(1e9, 1e9, 0.9, 1e9)
        assertEquals(a.reason, b.reason)
        assertFalse(a.resolved)
    }

    // 主路径：两次成立判定各计一次，readyCount=2。
    @Test
    fun `ready count accumulates on compliant evaluations`() {
        val h = host()
        h.evaluate(100.0, 60.0, 0.4, 12.0)
        h.evaluate(500.0, 500.0, 1.0, 500.0)
        assertEquals(2, h.stats().readyCount)
    }

    // 边界：最小边长 10×10、孔隙 0.5、香料 0.1 等于下限仍成立，面积 100，留香 0.72 小时。
    @Test
    fun `minimum bounds accepted with concrete derived values`() {
        val h = host()
        val r = h.evaluate(10.0, 10.0, 0.5, 0.1)
        assertEquals(SachetformReason.READY, r.reason)
        assertEquals(100.0, r.breathAreaMm2, 1e-9)
        assertEquals(0.72, r.durationHours, 1e-9)
    }
}
