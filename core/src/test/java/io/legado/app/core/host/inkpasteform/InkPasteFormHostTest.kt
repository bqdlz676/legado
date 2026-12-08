package io.legado.app.core.host.inkpasteform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 盒身形制判定自测。
 * 覆盖：合格核算、四路边界越界、盖身配合、NaN/Inf、边界值、幂等、统计入账与空态。
 */
class InkPasteFormHostTest {

    private val host = InkPasteFormHost()

    @Test
    fun `合格样核算容泥体积`() {
        val r = host.evaluate(40.0, 20.0, 50.0)
        assertEquals(FormCode.OK, r.code)
        // 圆柱体积 π·20²·20，换算毫升；与公式同口径核对正数值。
        assertTrue(r.capacityMl > 20.0)
        assertTrue(r.volumeMm3 > 0.0)
    }

    @Test
    fun `合格样密封面宽为半径之差`() {
        val r = host.evaluate(40.0, 20.0, 50.0)
        assertEquals(5.0, r.rimWidthMm, 1e-9)
    }

    @Test
    fun `可钤次数向下取整`() {
        val r = host.evaluate(40.0, 20.0, 50.0)
        assertTrue(r.stamps >= 0L)
        // 次数不超过体积除以单次蘸泥量的实算值。
        assertTrue(r.stamps <= r.volumeMm3 / PER_STAMP_MM3)
    }

    @Test
    fun `盒径过小判越界`() {
        val r = host.evaluate(5.0, 20.0, 30.0)
        assertEquals(FormCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun `盒径过大判越界`() {
        val r = host.evaluate(200.0, 20.0, 210.0)
        assertEquals(FormCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun `盒深过小判越界`() {
        val r = host.evaluate(40.0, 2.0, 50.0)
        assertEquals(FormCode.ERR_DEPTH, r.code)
    }

    @Test
    fun `盒深过大判越界`() {
        val r = host.evaluate(40.0, 90.0, 50.0)
        assertEquals(FormCode.ERR_DEPTH, r.code)
    }

    @Test
    fun `盖径过小判越界`() {
        val r = host.evaluate(40.0, 20.0, 5.0)
        assertEquals(FormCode.ERR_LID, r.code)
    }

    @Test
    fun `盖径过大判越界`() {
        val r = host.evaluate(40.0, 20.0, 300.0)
        assertEquals(FormCode.ERR_LID, r.code)
    }

    @Test
    fun `盖径小于盒径判配合错误`() {
        val r = host.evaluate(40.0, 20.0, 30.0)
        assertEquals(FormCode.ERR_LID_NARROW, r.code)
        assertTrue(r.rimWidthMm < 0.0)
    }

    @Test
    fun `NaN 参数判非法不抛异常`() {
        val r = host.evaluate(Double.NaN, 20.0, 50.0)
        assertEquals(FormCode.ERR_NAN, r.code)
    }

    @Test
    fun `无穷大参数判非法不抛异常`() {
        val r = host.evaluate(40.0, Double.POSITIVE_INFINITY, 50.0)
        assertEquals(FormCode.ERR_NAN, r.code)
    }

    @Test
    fun `盒径边界下限与上限均合格`() {
        val low = host.evaluate(MIN_DIAMETER_MM, MIN_DEPTH_MM, MIN_LID_DIAMETER_MM)
        val high = host.evaluate(MAX_DIAMETER_MM, MAX_DEPTH_MM, MAX_LID_DIAMETER_MM)
        assertEquals(FormCode.OK, low.code)
        assertEquals(FormCode.OK, high.code)
    }

    @Test
    fun `同输入两次核算结果一致幂等`() {
        val first = host.evaluate(42.0, 18.0, 48.0)
        val second = host.evaluate(42.0, 18.0, 48.0)
        assertEquals(first.code, second.code)
        assertEquals(first.capacityMl, second.capacityMl, 1e-12)
        assertEquals(first.stamps, second.stamps)
    }

    @Test
    fun `盖径等于盒径密封面宽为零仍合格`() {
        val r = host.evaluate(40.0, 20.0, 40.0)
        assertEquals(FormCode.OK, r.code)
        assertEquals(0.0, r.rimWidthMm, 1e-9)
    }

    @Test
    fun `统计入账区分合格与越界`() {
        val stats = InkPasteFormStats()
        stats.record(host.evaluate(40.0, 20.0, 50.0))
        stats.record(host.evaluate(5.0, 20.0, 30.0))
        val s = stats.snapshot()
        assertEquals(2, s.totalCalls)
        assertEquals(1, s.okCalls)
        assertEquals(1, s.errCalls)
    }

    @Test
    fun `统计空态均值与峰值为零`() {
        val stats = InkPasteFormStats()
        val s = stats.snapshot()
        assertEquals(0, s.totalCalls)
        assertEquals(0.0, s.avgCapacityMl, 1e-12)
        assertEquals(0L, s.maxStamps)
        assertEquals(0.0, stats.okRatio(), 1e-12)
    }

    @Test
    fun `统计重置后账目归零`() {
        val stats = InkPasteFormStats()
        stats.record(host.evaluate(40.0, 20.0, 50.0))
        stats.reset()
        assertEquals(0, stats.snapshot().totalCalls)
    }

    @Test
    fun `按印面边长推荐盒样`() {
        val ok = host.recommendForSeal(30.0)
        assertEquals(FormCode.OK, ok.code)
        assertTrue(ok.diameterMm >= 30.0)
        val bad = host.recommendForSeal(-5.0)
        assertEquals(FormCode.ERR_DIAMETER, bad.code)
    }

    @Test
    fun `对比两盒容量大小与越界兜底`() {
        val left = host.evaluate(40.0, 20.0, 50.0)
        val right = host.evaluate(30.0, 20.0, 30.0)
        val cmp = host.compare(left, right)
        assertEquals("left", cmp.larger)
        assertTrue(cmp.capacityDeltaMl > 0.0)
        val same = host.compare(left, host.evaluate(40.0, 20.0, 40.0))
        assertEquals("tie", same.larger)
        val broken = host.evaluate(5.0, 20.0, 30.0)
        val fallback = host.compare(broken, right)
        assertEquals("tie", fallback.larger)
        assertEquals(0.0, fallback.capacityDeltaMl, 1e-12)
    }

    @Test
    fun `印面占地比合格为正越界为零`() {
        val ok = host.evaluate(40.0, 20.0, 50.0)
        val ratio = host.sealFootprintRatio(ok, 20.0)
        assertTrue(ratio > 0.0)
        assertTrue(ratio < 1.0)
        val broken = host.evaluate(5.0, 20.0, 30.0)
        assertEquals(0.0, host.sealFootprintRatio(broken, 20.0), 1e-12)
        assertEquals(0.0, host.sealFootprintRatio(ok, 0.0), 1e-12)
    }

    @Test
    fun `统计厚边只数极差与错误码分档`() {
        val stats = InkPasteFormStats()
        stats.record(host.evaluate(40.0, 20.0, 50.0))
        stats.record(host.evaluate(30.0, 20.0, 30.0))
        stats.record(host.evaluate(5.0, 20.0, 30.0))
        val s = stats.snapshot()
        assertEquals(2, stats.boxesWithRimAtLeast(0.0))
        assertEquals(1, stats.boxesWithRimAtLeast(5.0))
        assertTrue(stats.capacitySpread() > 0.0)
        assertEquals(1, s.errByCode[FormCode.ERR_DIAMETER])
        assertEquals(2.0 / 3.0, stats.okRatio(), 1e-12)
    }
}
