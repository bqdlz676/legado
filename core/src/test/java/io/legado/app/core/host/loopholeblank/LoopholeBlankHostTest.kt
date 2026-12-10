package io.legado.app.core.host.loopholeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 测试（JUnit4）。
 * 覆盖：空铺首、零环径、负兽面径、全 NaN、极巨、极微六类，
 * 以及非法类别、区间归属、幂等、空态、等值归属。
 */
class LoopholeBlankHostTest {

    @Test
    fun `空铺首按标准样件兜底且标记已恢复`() {
        val o = LoopholeBlankHost.handle(CASE_EMPTY, Double.NaN, Double.NaN, Double.NaN)
        assertTrue(o.recovered)
        assertTrue(LoopholeBlankHost.isNominal(o))
        assertTrue(o.reason.isNotEmpty())
    }

    @Test
    fun `零环径夹回最小环径`() {
        val o = LoopholeBlankHost.handle(CASE_ZERO_RING, 120.0, 0.0, 12.0)
        assertTrue(o.recovered)
        assertEquals(BLANK_RING_MIN, o.fallback.second, 1e-9)
        assertEquals(120.0, o.fallback.first, 1e-9)
    }

    @Test
    fun `负兽面径夹回最小兽面径`() {
        val o = LoopholeBlankHost.handle(CASE_NEG_FACE, -30.0, 140.0, 12.0)
        assertTrue(o.recovered)
        assertEquals(BLANK_FACE_MIN, o.fallback.first, 1e-9)
    }

    @Test
    fun `三径全 NaN 按标准样件兜底`() {
        val o = LoopholeBlankHost.handle(CASE_ALL_NAN, Double.NaN, Double.NaN, Double.NaN)
        assertTrue(o.recovered)
        assertTrue(LoopholeBlankHost.isNominal(o))
    }

    @Test
    fun `极巨尺寸逐径夹回上限`() {
        val o = LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0)
        assertTrue(o.recovered)
        assertEquals(BLANK_FACE_MAX, o.fallback.first, 1e-9)
        assertEquals(BLANK_RING_MAX, o.fallback.second, 1e-9)
        assertEquals(BLANK_BAR_MAX, o.fallback.third, 1e-9)
    }

    @Test
    fun `极微尺寸逐径夹回下限`() {
        val o = LoopholeBlankHost.handle(CASE_TINY, 1.0, 2.0, 0.1)
        assertTrue(o.recovered)
        assertEquals(BLANK_FACE_MIN, o.fallback.first, 1e-9)
        assertEquals(BLANK_RING_MIN, o.fallback.second, 1e-9)
        assertEquals(BLANK_BAR_MIN, o.fallback.third, 1e-9)
    }

    @Test
    fun `兜底结果三径均在合法区间内`() {
        val cases = listOf(
            LoopholeBlankHost.handle(CASE_EMPTY, Double.NaN, Double.NaN, Double.NaN),
            LoopholeBlankHost.handle(CASE_ZERO_RING, 120.0, 0.0, 12.0),
            LoopholeBlankHost.handle(CASE_NEG_FACE, -30.0, 140.0, 12.0),
            LoopholeBlankHost.handle(CASE_ALL_NAN, Double.NaN, Double.NaN, Double.NaN),
            LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0),
            LoopholeBlankHost.handle(CASE_TINY, 1.0, 2.0, 0.1)
        )
        for (o in cases) {
            assertTrue(LoopholeBlankHost.isWithinBounds(o))
        }
    }

    @Test
    fun `未登记类别码不标记已恢复但仍给确定样件`() {
        val o = LoopholeBlankHost.handle("UNKNOWN_CASE", 120.0, 140.0, 12.0)
        assertFalse(o.recovered)
        assertTrue(LoopholeBlankHost.isNominal(o))
    }

    @Test
    fun `同一请求两次兜底一致即幂等`() {
        val a = LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0)
        val b = LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0)
        assertEquals(a.fallback, b.fallback)
        assertEquals(a.recovered, b.recovered)
    }

    @Test
    fun `超大数量级输入不抛异常并夹回上限`() {
        val o = LoopholeBlankHost.handle(CASE_HUGE, 1e9, 1e9, 1e9)
        assertTrue(o.recovered)
        assertTrue(LoopholeBlankHost.isWithinBounds(o))
    }

    @Test
    fun `零环径下合法截面径原样保留`() {
        val o = LoopholeBlankHost.handle(CASE_ZERO_RING, 120.0, 0.0, 18.0)
        assertEquals(18.0, o.fallback.third, 1e-9)
    }

    @Test
    fun `统计层六类全覆盖判定为真`() {
        val batch = listOf(
            LoopholeBlankHost.handle(CASE_EMPTY, Double.NaN, Double.NaN, Double.NaN),
            LoopholeBlankHost.handle(CASE_ZERO_RING, 120.0, 0.0, 12.0),
            LoopholeBlankHost.handle(CASE_NEG_FACE, -30.0, 140.0, 12.0),
            LoopholeBlankHost.handle(CASE_ALL_NAN, Double.NaN, Double.NaN, Double.NaN),
            LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0),
            LoopholeBlankHost.handle(CASE_TINY, 1.0, 2.0, 0.1)
        )
        val stats = LoopholeBlankStats.summarize(batch)
        assertTrue(stats.allSixCovered)
        assertEquals(6, stats.total)
        assertEquals(6, stats.recoveredCount)
        assertEquals(1.0, stats.recoveredRate, 1e-9)
    }

    @Test
    fun `统计层缺类时覆盖判定为假`() {
        val batch = listOf(LoopholeBlankHost.handle(CASE_EMPTY, Double.NaN, Double.NaN, Double.NaN))
        val stats = LoopholeBlankStats.summarize(batch)
        assertFalse(stats.allSixCovered)
        assertEquals(1, LoopholeBlankStats.countOf(stats, CASE_EMPTY))
    }

    @Test
    fun `空批次统计为零值且不出错`() {
        val stats = LoopholeBlankStats.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.recoveredRate, 1e-9)
        assertEquals(0.0, LoopholeBlankStats.withinBoundsRate(stats), 1e-9)
    }

    @Test
    fun `混合 NaN 与合法值仍返回确定对象`() {
        val o = LoopholeBlankHost.handle(CASE_ALL_NAN, Double.NaN, 140.0, Double.NaN)
        assertTrue(o.recovered)
        assertTrue(LoopholeBlankHost.isWithinBounds(o))
    }

    @Test
    fun `每条兜底结果均带原因备注`() {
        val o = LoopholeBlankHost.handle(CASE_NEG_FACE, -30.0, 140.0, 12.0)
        assertTrue(o.reason.isNotEmpty())
        assertTrue(o.note.isNotEmpty())
    }

    // 单径夹回：NaN 取默认、越界裁边、合法原值保留。
    @Test
    fun `三径单独夹回口径`() {
        assertEquals(FACE_DEFAULT, LoopholeBlankHost.clampFace(Double.NaN), 1e-9)
        assertEquals(BLANK_FACE_MIN, LoopholeBlankHost.clampFace(1.0), 1e-9)
        assertEquals(BLANK_FACE_MAX, LoopholeBlankHost.clampFace(9999.0), 1e-9)
        assertEquals(120.0, LoopholeBlankHost.clampFace(120.0), 1e-9)
        assertEquals(RING_DEFAULT, LoopholeBlankHost.clampRing(Double.NaN), 1e-9)
        assertEquals(BLANK_RING_MIN, LoopholeBlankHost.clampRing(2.0), 1e-9)
        assertEquals(BLANK_RING_MAX, LoopholeBlankHost.clampRing(9999.0), 1e-9)
        assertEquals(BAR_DEFAULT, LoopholeBlankHost.clampBar(Double.NaN), 1e-9)
        assertEquals(BLANK_BAR_MIN, LoopholeBlankHost.clampBar(0.1), 1e-9)
        assertEquals(BLANK_BAR_MAX, LoopholeBlankHost.clampBar(100.0), 1e-9)
    }

    @Test
    fun `兽面径上下限闭端合法值原样保留`() {
        // FACE_MAX=400.0、FACE_MIN=20.0 为闭端：恰等于界限不裁边，原值保留。
        assertEquals(BLANK_FACE_MAX, LoopholeBlankHost.clampFace(400.0), 1e-9)
        assertEquals(BLANK_FACE_MIN, LoopholeBlankHost.clampFace(20.0), 1e-9)
    }

    @Test
    fun `兽面径紧邻界外第一值夹回界限`() {
        // 400.01 紧邻上界外、19.99 紧邻下界外，分别夹回 400.0 与 20.0。
        assertEquals(BLANK_FACE_MAX, LoopholeBlankHost.clampFace(400.01), 1e-9)
        assertEquals(BLANK_FACE_MIN, LoopholeBlankHost.clampFace(19.99), 1e-9)
    }

    @Test
    fun `检测紧邻兽面径界外分极巨极微`() {
        // 400.01 > FACE_MAX 判极巨；19.99 < FACE_MIN 判极微。
        assertEquals(CASE_HUGE, LoopholeBlankHost.detectCase(400.01, 140.0, 12.0))
        assertEquals(CASE_TINY, LoopholeBlankHost.detectCase(19.99, 140.0, 12.0))
    }

    // 标准样件三元组与偏离样件总差。
    @Test
    fun `样件三元组与偏离值`() {
        assertEquals(Triple(FACE_DEFAULT, RING_DEFAULT, BAR_DEFAULT), LoopholeBlankHost.nominalTriple())
        val huge = LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0)
        assertEquals(688.0, LoopholeBlankHost.deviationFromNominal(huge), 1e-9)
    }

    // 前置识别：全 NaN / 超上限 / 低于下限。
    @Test
    fun `异常前置识别`() {
        assertTrue(LoopholeBlankHost.allNaN(Double.NaN, Double.NaN, Double.NaN))
        assertFalse(LoopholeBlankHost.allNaN(Double.NaN, 140.0, Double.NaN))
        assertTrue(LoopholeBlankHost.anyHuge(9999.0, 140.0, 12.0))
        assertFalse(LoopholeBlankHost.anyHuge(120.0, 140.0, 12.0))
        assertFalse(LoopholeBlankHost.anyHuge(Double.NaN, Double.NaN, Double.NaN))
        assertTrue(LoopholeBlankHost.anyTiny(1.0, 140.0, 12.0))
        assertFalse(LoopholeBlankHost.anyTiny(120.0, 140.0, 12.0))
    }

    // 类别启发式识别：六类顺序短路 + 正常回落 EMPTY。
    @Test
    fun `启发式类别识别分流`() {
        assertEquals(CASE_ALL_NAN, LoopholeBlankHost.detectCase(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(CASE_ZERO_RING, LoopholeBlankHost.detectCase(120.0, 0.0, 12.0))
        assertEquals(CASE_NEG_FACE, LoopholeBlankHost.detectCase(-30.0, 140.0, 12.0))
        assertEquals(CASE_HUGE, LoopholeBlankHost.detectCase(9999.0, 140.0, 12.0))
        assertEquals(CASE_TINY, LoopholeBlankHost.detectCase(1.0, 140.0, 12.0))
        assertEquals(CASE_EMPTY, LoopholeBlankHost.detectCase(120.0, 140.0, 12.0))
    }

    // 统计层：分类别计数、未恢复条数、最大偏离。
    @Test
    fun `统计分类别计数与偏离`() {
        val batch = listOf(
            LoopholeBlankHost.handle(CASE_EMPTY, Double.NaN, Double.NaN, Double.NaN),
            LoopholeBlankHost.handle(CASE_HUGE, 9999.0, 800.0, 100.0),
            LoopholeBlankHost.handle("UNKNOWN_CASE", 120.0, 140.0, 12.0)
        )
        val stats = LoopholeBlankStats.summarize(batch)
        assertEquals(1, LoopholeBlankStats.countOf(stats, CASE_HUGE))
        assertEquals(1, LoopholeBlankStats.recoveredCountOf(stats, CASE_EMPTY))
        assertEquals(1, LoopholeBlankStats.unrecoveredCount(stats))
        assertEquals(688.0, LoopholeBlankStats.maxDeviation(stats), 1e-9)
    }
}
