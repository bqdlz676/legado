package io.legado.app.core.host.crossbowform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 形制包测试：覆盖正常推算、量程边界、非法入参、几何闭合、幂等、空态统计与除零防护。
class CrossbowformHostTest {

    private val host = CrossbowformHost()

    @Test
    fun `正常入参形制有效`() {
        val model = host.compute(60.0, 80.0, 60.0)
        assertEquals(FORM_OK, model.code)
        assertTrue(model.isValid())
    }

    @Test
    fun `弓面跨距取弦长直线段`() {
        val model = host.compute(60.0, 80.0, 60.0)
        assertEquals(80.0, model.span, 1e-9)
    }

    @Test
    fun `拱高按等腰三角推算`() {
        val model = host.compute(60.0, 80.0, 60.0)
        val expected = Math.sqrt(60.0 * 60.0 - 40.0 * 40.0)
        assertEquals(expected, model.braceHeight, 1e-6)
    }

    @Test
    fun `上弦余量为两臂总长减弦长`() {
        val model = host.compute(60.0, 80.0, 60.0)
        assertEquals(40.0, model.stringMargin, 1e-9)
    }

    @Test
    fun `射程按力与拱高比折算`() {
        val model = host.compute(60.0, 80.0, 60.0)
        val expected = 60.0 * (model.braceHeight / 60.0) * RANGE_FACTOR
        assertEquals(expected, model.effectiveRange, 1e-6)
    }

    @Test
    fun `下边界量程三件有效`() {
        val model = host.compute(LIMB_MIN, STRING_MIN, FORCE_MIN)
        assertEquals(FORM_OK, model.code)
    }

    @Test
    fun `上边界量程三件有效`() {
        val model = host.compute(LIMB_MAX, STRING_MAX, FORCE_MAX)
        assertEquals(FORM_OK, model.code)
    }

    @Test
    fun `零臂长判越界`() {
        val model = host.compute(0.0, 80.0, 60.0)
        assertEquals(FORM_ERR_LIMB, model.code)
    }

    @Test
    fun `超上限臂长判越界`() {
        val model = host.compute(121.0, 80.0, 60.0)
        assertEquals(FORM_ERR_LIMB, model.code)
    }

    @Test
    fun `零弦长判越界`() {
        val model = host.compute(60.0, 0.0, 60.0)
        assertEquals(FORM_ERR_STRING, model.code)
    }

    @Test
    fun `负张弦力判越界`() {
        val model = host.compute(60.0, 80.0, -1.0)
        assertEquals(FORM_ERR_FORCE, model.code)
    }

    @Test
    fun `臂长 NaN 判数值脏`() {
        val model = host.compute(Double.NaN, 80.0, 60.0)
        assertEquals(FORM_ERR_NUMERIC, model.code)
    }

    @Test
    fun `弦长超过两臂总长判几何不闭合`() {
        val model = host.compute(30.0, 70.0, 10.0)
        assertEquals(FORM_ERR_GEOM, model.code)
        assertTrue(!model.geometryClosed())
    }

    @Test
    fun `重复推算幂等一致`() {
        val first = host.compute(60.0, 80.0, 60.0)
        val second = host.compute(60.0, 80.0, 60.0)
        assertEquals(first.fingerprint(), second.fingerprint())
        assertEquals(first.effectiveRange, second.effectiveRange, 1e-9)
    }

    @Test
    fun `极小合法值不除零`() {
        val model = host.compute(LIMB_MIN, STRING_MIN, FORCE_MIN)
        assertTrue(model.braceHeight >= 0.0)
        assertTrue(model.rangePerForce() >= 0.0)
    }

    @Test
    fun `强弩分界力恰好入强弩档`() {
        val model = host.compute(60.0, 80.0, BOUND_STRONG_FORCE)
        assertTrue(model.isStrong())
    }

    @Test
    fun `批量统计有效与非法计数`() {
        val items = host.computeBatch(
            listOf(
                Triple(60.0, 80.0, 60.0),
                Triple(0.0, 80.0, 60.0),
                Triple(30.0, 70.0, 10.0)
            )
        )
        val stats = CrossbowformStatsCollector().tally(items)
        assertEquals(3, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(2, stats.invalid)
    }

    @Test
    fun `空批量统计回落零不除零`() {
        val stats = CrossbowformStatsCollector().tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.averageRange, 1e-9)
        assertEquals(0.0, stats.maxForce, 1e-9)
    }

    @Test
    fun `validate code order numeric limb string force geom`() {
        assertEquals(FORM_OK, host.validate(60.0, 80.0, 60.0))
        assertEquals(FORM_ERR_LIMB, host.validate(0.0, 80.0, 60.0))
        assertEquals(FORM_ERR_STRING, host.validate(60.0, 0.0, 60.0))
        assertEquals(FORM_ERR_FORCE, host.validate(60.0, 80.0, -1.0))
        assertEquals(FORM_ERR_GEOM, host.validate(30.0, 70.0, 10.0))
    }

    @Test
    fun `helper fallbacks on invalid input`() {
        assertEquals(80.0, host.spanOf(80.0), 1e-9)
        assertEquals(0.0, host.spanOf(0.0), 1e-9)
        assertEquals(40.0, host.marginOf(60.0, 80.0), 1e-9)
        assertEquals(0.0, host.marginOf(0.0, 80.0), 1e-9)
        val ok = host.compute(60.0, 80.0, 60.0)
        // rangeOf 口径为力×拱高比×系数，与 effectiveRange 同口径（CrossbowformHost:115-119），不再除力
        assertEquals(ok.effectiveRange, host.rangeOf(60.0, ok.braceHeight, 60.0), 1e-9)
        assertEquals(0.0, host.rangeOf(-1.0, ok.braceHeight, 60.0), 1e-9)
    }

    @Test
    fun `valid only filter and in range`() {
        val items = host.computeBatch(listOf(Triple(60.0, 80.0, 60.0), Triple(0.0, 80.0, 60.0)))
        assertEquals(1, host.validOnly(items).size)
        assertTrue(host.inRange(60.0, 80.0, 60.0))
        assertFalse(host.inRange(0.0, 80.0, 60.0))
    }

    @Test
    fun `model flags fingerprint summary`() {
        val m = host.compute(60.0, 80.0, 60.0)
        assertTrue(m.geometryClosed())
        assertTrue(m.marginAdequate())
        assertEquals(m.effectiveRange / 60.0, m.rangePerForce(), 1e-9)
        assertTrue(m.fingerprint().contains("60.0"))
        assertTrue(m.summary().contains("射程"))
    }

    @Test
    fun `stats tally averages force margin brace`() {
        val items = host.computeBatch(
            listOf(
                Triple(60.0, 80.0, 60.0),
                Triple(60.0, 80.0, 150.0),
                Triple(0.0, 80.0, 60.0)
            )
        )
        val stats = CrossbowformStatsCollector().tally(items)
        assertEquals(2, stats.valid)
        assertEquals(150.0, stats.maxForce, 1e-9)
        assertEquals(105.0, stats.averageForce, 1e-9)
        assertEquals(80.0, stats.totalMargin, 1e-9)
        assertEquals(40.0, stats.averageMargin, 1e-9)
        val brace = Math.sqrt(60.0 * 60.0 - 40.0 * 40.0)
        assertEquals(brace, stats.maxBrace, 1e-6)
    }

    @Test
    fun `stats reject strong tight closed brace per force`() {
        val items = host.computeBatch(
            listOf(
                Triple(60.0, 80.0, 60.0),
                Triple(60.0, 80.0, 150.0),
                Triple(0.0, 80.0, 60.0)
            )
        )
        val collector = CrossbowformStatsCollector()
        assertEquals(1.0 / 3.0, collector.rejectRate(items), 1e-9)
        assertEquals(1, collector.strongCount(items))
        assertEquals(2, collector.tightStringCount(items))
        assertEquals(2, collector.closedGeometryCount(items))
        val brace = Math.sqrt(60.0 * 60.0 - 40.0 * 40.0)
        assertEquals(2.0 * brace, collector.totalBrace(items), 1e-6)
        assertTrue(collector.averageRangePerForce(items) > 0.0)
    }
}
