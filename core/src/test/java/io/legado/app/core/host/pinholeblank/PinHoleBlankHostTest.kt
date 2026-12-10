package io.legado.app.core.host.pinholeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主测试：逐档命中、回退取值、夹取边界、空态与幂等。
 */
class PinHoleBlankHostTest {

    @Test
    fun `空釜身三零命中空身档并回退中性值`() {
        val m = PinHoleBlankHost.blank(0.0, 0.0, 0.0)
        assertEquals(PinHoleBlankHost.CASE_EMPTY_BODY, m.caseCode)
        assertTrue(m.isRecovered)
        assertEquals(PinHoleBlankHost.DEFAULT_MOUTH, m.recoveredMouth, 1e-9)
        assertEquals(PinHoleBlankHost.DEFAULT_BELLY, m.recoveredBelly, 1e-9)
        assertEquals(PinHoleBlankHost.DEFAULT_DEPTH, m.recoveredDepth, 1e-9)
    }

    @Test
    fun `零口径命中零口径档且腹身保留`() {
        val m = PinHoleBlankHost.blank(0.0, 220.0, 120.0)
        assertEquals(PinHoleBlankHost.CASE_ZERO_MOUTH, m.caseCode)
        assertEquals(220.0, m.recoveredBelly, 1e-9)
        assertEquals(120.0, m.recoveredDepth, 1e-9)
    }

    @Test
    fun `负腹深命中负尺寸档且腹深回退中性值`() {
        val m = PinHoleBlankHost.blank(180.0, 220.0, -30.0)
        assertEquals(PinHoleBlankHost.CASE_NEGATIVE_DEPTH, m.caseCode)
        assertEquals(PinHoleBlankHost.DEFAULT_DEPTH, m.recoveredDepth, 1e-9)
        assertEquals(180.0, m.recoveredMouth, 1e-9)
    }

    @Test
    fun `三参数全 NaN 命中全 NaN 档`() {
        val m = PinHoleBlankHost.blank(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(PinHoleBlankHost.CASE_ALL_NAN, m.caseCode)
        assertEquals(PinHoleBlankHost.DEFAULT_MOUTH, m.recoveredMouth, 1e-9)
    }

    @Test
    fun `超上限命中极巨档并夹回上限以内`() {
        val m = PinHoleBlankHost.blank(200000.0, 220.0, 120.0)
        assertEquals(PinHoleBlankHost.CASE_TOO_HUGE, m.caseCode)
        assertTrue(m.recoveredMouth <= PinHoleBlankHost.MAX_DIM)
    }

    @Test
    fun `低于下限命中极微档并抬到下限以上`() {
        val m = PinHoleBlankHost.blank(180.0, 0.5, 120.0)
        assertEquals(PinHoleBlankHost.CASE_TOO_TINY, m.caseCode)
        assertTrue(m.recoveredBelly >= PinHoleBlankHost.MIN_DIM)
    }

    @Test
    fun `有效形制不兜底且回退值等于原值`() {
        val m = PinHoleBlankHost.blank(180.0, 220.0, 120.0)
        assertEquals(PinHoleBlankHost.CASE_VALID, m.caseCode)
        assertFalse(m.isRecovered)
        assertEquals(180.0, m.recoveredMouth, 1e-9)
        assertEquals(220.0, m.recoveredBelly, 1e-9)
        assertEquals(120.0, m.recoveredDepth, 1e-9)
    }

    @Test
    fun `每条注记档位名与注记文本非空`() {
        val m = PinHoleBlankHost.blank(0.0, 0.0, 0.0)
        assertTrue(m.caseLabel.isNotEmpty())
        assertTrue(m.note.isNotEmpty())
    }

    @Test
    fun `同一入参两次兜底结果一致`() {
        val first = PinHoleBlankHost.blank(180.0, 0.5, -30.0)
        val second = PinHoleBlankHost.blank(180.0, 0.5, -30.0)
        assertEquals(first, second)
    }

    @Test
    fun `统计分流兜底与有效条目`() {
        val items = listOf(
            PinHoleBlankHost.blank(0.0, 0.0, 0.0),
            PinHoleBlankHost.blank(180.0, 220.0, 120.0),
            PinHoleBlankHost.blank(180.0, 0.5, 120.0)
        )
        val stats = PinHoleBlankStatsBuilder.build(items)
        assertEquals(3, stats.totalCount)
        assertEquals(2, stats.recoveredCount)
        assertEquals(1, stats.validCount)
    }

    @Test
    fun `空条目统计返回零值不抛异常`() {
        val stats = PinHoleBlankStatsBuilder.build(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0.0, stats.recoveryRatio, 1e-9)
    }

    @Test
    fun `负腹径同样归入负尺寸档`() {
        val m = PinHoleBlankHost.blank(180.0, -20.0, 120.0)
        assertEquals(PinHoleBlankHost.CASE_NEGATIVE_DEPTH, m.caseCode)
    }

    @Test
    fun `无穷大入参归入全 NaN 档`() {
        val m = PinHoleBlankHost.blank(Double.POSITIVE_INFINITY, 220.0, 120.0)
        assertEquals(PinHoleBlankHost.CASE_ALL_NAN, m.caseCode)
    }

    @Test
    fun `极巨段夹取到上限值`() {
        val m = PinHoleBlankHost.blank(300000.0, 220.0, 120.0)
        assertEquals(PinHoleBlankHost.MAX_DIM, m.recoveredMouth, 1e-9)
    }

    @Test
    fun `极微段抬到下限值`() {
        val m = PinHoleBlankHost.blank(180.0, 0.2, 120.0)
        assertEquals(PinHoleBlankHost.MIN_DIM, m.recoveredBelly, 1e-9)
    }

    @Test
    fun `统计六档键全部铺出空档为零`() {
        val stats = PinHoleBlankStatsBuilder.build(emptyList())
        for (code in PinHoleBlankHost.blankCases()) {
            assertEquals(0, PinHoleBlankStatsBuilder.countOf(stats, code))
        }
    }

    @Test
    fun `零口径保留为正的腹径腹深`() {
        val m = PinHoleBlankHost.blank(0.0, 200.0, 90.0)
        assertEquals(200.0, m.recoveredBelly, 1e-9)
        assertEquals(90.0, m.recoveredDepth, 1e-9)
    }

    @Test
    fun `classify defaults label helpers`() {
        assertEquals(PinHoleBlankHost.CASE_EMPTY_BODY, PinHoleBlankHost.classifyCode(0.0, 0.0, 0.0))
        assertEquals(PinHoleBlankHost.CASE_ZERO_MOUTH, PinHoleBlankHost.classifyCode(0.0, 220.0, 120.0))
        assertEquals(PinHoleBlankHost.CASE_NEGATIVE_DEPTH, PinHoleBlankHost.classifyCode(180.0, -20.0, 120.0))
        assertEquals(PinHoleBlankHost.CASE_ALL_NAN, PinHoleBlankHost.classifyCode(Double.NaN, 220.0, 120.0))
        assertEquals(PinHoleBlankHost.CASE_TOO_HUGE, PinHoleBlankHost.classifyCode(200000.0, 220.0, 120.0))
        assertEquals(PinHoleBlankHost.CASE_TOO_TINY, PinHoleBlankHost.classifyCode(180.0, 0.5, 120.0))
        assertEquals(PinHoleBlankHost.CASE_VALID, PinHoleBlankHost.classifyCode(180.0, 220.0, 120.0))

        assertEquals(Triple(180.0, 220.0, 120.0), PinHoleBlankHost.defaultDimensions())
        assertEquals("极巨", PinHoleBlankHost.caseLabelOf(PinHoleBlankHost.CASE_TOO_HUGE))
        assertTrue(PinHoleBlankHost.isDefaultRecovered(PinHoleBlankHost.blank(0.0, 0.0, 0.0)))
        assertFalse(PinHoleBlankHost.isDefaultRecovered(PinHoleBlankHost.blank(180.0, 220.0, 120.0)))
    }

    @Test
    fun `zero flag finite flag volume`() {
        val zeroMouth = PinHoleBlankHost.blank(0.0, 220.0, 120.0)
        assertTrue(zeroMouth.hasZeroDimension)
        val valid = PinHoleBlankHost.blank(180.0, 220.0, 120.0)
        assertFalse(valid.hasZeroDimension)
        assertTrue(valid.originalFinite)
        assertTrue(valid.recoveredVolume > 0.0)
        val nan = PinHoleBlankHost.blank(Double.NaN, 220.0, 120.0)
        assertFalse(nan.originalFinite)
    }
}
