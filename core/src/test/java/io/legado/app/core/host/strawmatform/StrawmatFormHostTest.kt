package io.legado.app.core.host.strawmatform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 席面形制模块验收：正常推算、边界值、非法入参、幂等与空态。 */
class StrawmatFormHostTest {

    private val host = StrawmatFormHost()
    private val statsHost = StrawmatFormStatsHost()

    @Test
    fun `正常席面推算通过校验`() {
        val r = host.compute(StrawmatFormInput(200.0, 150.0, 2.0))
        assertTrue(r.valid)
        assertEquals(StrawmatFormConst.CODE_OK, r.code)
    }

    @Test
    fun `面积等于宽乘长`() {
        val r = host.compute(StrawmatFormInput(200.0, 150.0, 2.0))
        assertEquals(30000.0, r.areaCm2, 1e-6)
    }

    @Test
    fun `编辫行数至少为一行`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 1.6))
        assertTrue(r.rowCount >= 1)
    }

    @Test
    fun `单行用料为正`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 1.6))
        assertTrue(r.stemPerRowCm > 0.0)
    }

    @Test
    fun `整席草茎总长为正`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 1.6))
        assertTrue(r.totalStemLengthCm > 0.0)
    }

    @Test
    fun `零席宽返回非正错误码`() {
        val r = host.compute(StrawmatFormInput(0.0, 80.0, 1.6))
        assertEquals(StrawmatFormConst.CODE_NON_POSITIVE, r.code)
        assertFalse(r.valid)
    }

    @Test
    fun `零席长返回非正错误码`() {
        val r = host.compute(StrawmatFormInput(120.0, 0.0, 1.6))
        assertEquals(StrawmatFormConst.CODE_NON_POSITIVE, r.code)
    }

    @Test
    fun `零草茎径返回非正错误码`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 0.0))
        assertEquals(StrawmatFormConst.CODE_NON_POSITIVE, r.code)
    }

    @Test
    fun `负草茎径返回非正错误码`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, -1.0))
        assertEquals(StrawmatFormConst.CODE_NON_POSITIVE, r.code)
    }

    @Test
    fun `NaN 席宽返回 NaN 错误码`() {
        val r = host.compute(StrawmatFormInput(Double.NaN, 80.0, 1.6))
        assertEquals(StrawmatFormConst.CODE_NAN, r.code)
    }

    @Test
    fun `NaN 草茎径返回 NaN 错误码`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, Double.NaN))
        assertEquals(StrawmatFormConst.CODE_NAN, r.code)
    }

    @Test
    fun `超上限席宽按极巨拒收`() {
        val r = host.compute(StrawmatFormInput(500.0, 80.0, 1.6))
        assertEquals(StrawmatFormConst.CODE_OVER_LIMIT, r.code)
    }

    @Test
    fun `超上限茎径按极巨拒收`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 25.0))
        assertEquals(StrawmatFormConst.CODE_OVER_LIMIT, r.code)
    }

    @Test
    fun `低于下限茎径按极微处理`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 0.1))
        assertEquals(StrawmatFormConst.CODE_BELOW_LIMIT, r.code)
    }

    @Test
    fun `单边取下限临界值仍有效`() {
        val r = host.compute(StrawmatFormInput(1.0, 80.0, 1.6))
        assertTrue(r.valid)
    }

    @Test
    fun `茎径取下限临界值仍有效`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 0.2))
        assertTrue(r.valid)
    }

    @Test
    fun `茎径取上限临界值仍有效`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 20.0))
        assertTrue(r.valid)
    }

    @Test
    fun `同入参两次推算结果一致幂等`() {
        val a = host.compute(StrawmatFormInput(120.0, 80.0, 1.6))
        val b = host.compute(StrawmatFormInput(120.0, 80.0, 1.6))
        assertEquals(a.areaCm2, b.areaCm2, 1e-9)
        assertEquals(a.rowCount, b.rowCount)
        assertEquals(a.totalStemLengthCm, b.totalStemLengthCm, 1e-9)
    }

    @Test
    fun `有效结果派生统计为正`() {
        val r = host.compute(StrawmatFormInput(120.0, 80.0, 1.6))
        val s = statsHost.summarize(r)
        assertTrue(s.areaM2 > 0.0)
        assertTrue(s.stemPerM2 >= 0.0)
        assertEquals(1, s.validCount)
    }

    @Test
    fun `批量汇总计入无效条目`() {
        val batch = host.computeBatch(
            listOf(
                StrawmatFormInput(120.0, 80.0, 1.6),
                StrawmatFormInput(0.0, 80.0, 1.6)
            )
        )
        val summary = statsHost.summarizeBatch(batch)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.invalidCount)
    }
}
