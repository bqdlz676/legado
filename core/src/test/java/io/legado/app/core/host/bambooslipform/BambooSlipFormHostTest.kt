package io.legado.app.core.host.bambooslipform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BambooSlipFormHost 单元测试：正常几何估算、取整方向、各类越界错误码、
 * 幂等、空批统计与分档归集。JUnit4。
 */
class BambooSlipFormHostTest {

    private val host = BambooSlipFormHost()
    private val stats = BambooSlipFormStats()

    /** 标准尺寸：成形且行数、每行字数、总载字均为正。 */
    @Test
    fun evaluateNormalGivesPositiveCapacity() {
        val r = host.evaluate(SlipFormInput(23.0, 1.2, 0.4))
        assertTrue(r.isValid)
        assertTrue(r.rowsPerSlip > 0)
        assertTrue(r.charsPerRow > 0)
        assertTrue(r.totalChars > 0)
    }

    /** 每行字数向下取整：余量不足一字不计入。 */
    @Test
    fun charsPerRowFloorDiscardsRemainder() {
        val perRow = host.charsPerRow(1.3, 0.4)
        assertEquals(2, perRow)
    }

    /** 总载字等于行数乘每行字数，不另加串文。 */
    @Test
    fun totalCharsEqualsRowsTimesPerRow() {
        val r = host.evaluate(SlipFormInput(20.0, 1.6, 0.4))
        assertEquals(r.rowsPerSlip * r.charsPerRow, r.totalChars)
    }

    /** 简长为零：判长非正，不抛异常。 */
    @Test
    fun zeroLengthReturnsLengthError() {
        val r = host.evaluate(SlipFormInput(0.0, 1.2, 0.4))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.LENGTH_NON_POSITIVE, r.errorCode)
    }

    /** 简宽为零：判宽非正。 */
    @Test
    fun zeroWidthReturnsWidthError() {
        val r = host.evaluate(SlipFormInput(20.0, 0.0, 0.4))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.WIDTH_NON_POSITIVE, r.errorCode)
    }

    /** 字径为零：判字径非正。 */
    @Test
    fun zeroDiameterReturnsDiameterError() {
        val r = host.evaluate(SlipFormInput(20.0, 1.2, 0.0))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.DIAMETER_NON_POSITIVE, r.errorCode)
    }

    /** 负宽：同样归入宽非正。 */
    @Test
    fun negativeWidthReturnsWidthError() {
        val r = host.evaluate(SlipFormInput(20.0, -1.0, 0.4))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.WIDTH_NON_POSITIVE, r.errorCode)
    }

    /** NaN 长：返回非数错误码而不崩。 */
    @Test
    fun nanLengthReturnsNotANumber() {
        val r = host.evaluate(SlipFormInput(Double.NaN, 1.2, 0.4))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.NOT_A_NUMBER, r.errorCode)
    }

    /** 正无穷宽：同样按非有限数拒算。 */
    @Test
    fun infiniteWidthReturnsNotANumber() {
        val r = host.evaluate(SlipFormInput(20.0, Double.POSITIVE_INFINITY, 0.4))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.NOT_A_NUMBER, r.errorCode)
    }

    /** 字径宽于简宽：判横排不下。 */
    @Test
    fun diameterWiderThanWidthReturnsTooWide() {
        val r = host.evaluate(SlipFormInput(20.0, 0.3, 0.5))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.DIAMETER_TOO_WIDE, r.errorCode)
    }

    /** 字径长于简长：判纵排不下。 */
    @Test
    fun diameterLongerThanLengthReturnsTooLong() {
        val r = host.evaluate(SlipFormInput(0.3, 1.2, 0.5))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.DIAMETER_TOO_LONG, r.errorCode)
    }

    /** 极巨简长：判越界。 */
    @Test
    fun oversizedLengthReturnsOversized() {
        val r = host.evaluate(SlipFormInput(200000.0, 1.2, 0.4))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.OVERSIZED, r.errorCode)
    }

    /** 极微字径：判越界。 */
    @Test
    fun undersizedDiameterReturnsUndersized() {
        val r = host.evaluate(SlipFormInput(20.0, 1.2, 1.0E-9))
        assertFalse(r.isValid)
        assertEquals(SlipFormCode.UNDERSIZED, r.errorCode)
    }

    /** 幂等：同一输入连算两次结果逐字段相等。 */
    @Test
    fun evaluateIsIdempotent() {
        val input = SlipFormInput(23.0, 1.2, 0.4)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first, second)
    }

    /** 留边生效：去掉边距的裸宽算不出这么多字。 */
    @Test
    fun sideMarginReducesCharsPerRow() {
        val withMargin = host.charsPerRow(1.2, 0.4)
        val raw = Math.floor(1.2 / 0.4).toInt()
        assertTrue(withMargin <= raw)
    }

    /** 空批统计：全零均值对象，不除零不崩。 */
    @Test
    fun summarizeEmptyBatchIsZero() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.validCount)
        assertEquals(0, s.invalidCount)
        assertEquals(0.0, s.averagePerSlip, 1.0E-9)
    }

    /** 混批统计：越界简只计入 invalid，不进均值。 */
    @Test
    fun summarizeMixedBatchSeparatesInvalid() {
        val ok = host.evaluate(SlipFormInput(23.0, 1.2, 0.4))
        val bad = host.evaluate(SlipFormInput(0.0, 1.2, 0.4))
        val s = stats.summarize(listOf(ok, bad))
        assertEquals(1, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(ok.totalChars.toLong(), s.totalCapacity)
    }

    /** 错误码归集：同一码计数叠加。 */
    @Test
    fun groupByErrorCountsCodes() {
        val bad = host.evaluate(SlipFormInput(0.0, 1.2, 0.4))
        val other = host.evaluate(SlipFormInput(20.0, 0.0, 0.4))
        val grouped = stats.groupByError(listOf(bad, other, bad))
        assertEquals(2, grouped[SlipFormCode.LENGTH_NON_POSITIVE])
        assertEquals(1, grouped[SlipFormCode.WIDTH_NON_POSITIVE])
    }
}
