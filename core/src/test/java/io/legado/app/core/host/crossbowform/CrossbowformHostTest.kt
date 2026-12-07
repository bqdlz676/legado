package io.legado.app.core.host.crossbowform

import org.junit.Assert.assertEquals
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
}
