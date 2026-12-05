package io.legado.app.core.a2.numfmt2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * numfmt2 四件（Model / NumFmtRules2 / NumFmtCore2 / NumFmtStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：三位千分位分组；小数位与四舍五入 / 银行家 / 截断 / 上进
 * 四档；科学计数尾数与指数；分组宽度可配、非法宽度推定回退；非有限数与负小数位判非法。
 */
class NumFmt2Test {

    /** 正例：默认三位千分位分组，1234567 → 1,234,567。 */
    @Test
    fun plainGroupingDefault() {
        val out = NumFmtCore2.format(1234567.0, decimals = 0)
        assertEquals("1,234,567", out.text)
        assertEquals(FmtMark2.PLAIN, out.mark)
    }

    /** 正例：两位小数 HALF_UP，3.14159 → 3.14。 */
    @Test
    fun twoDecimalsHalfUp() {
        val out = NumFmtCore2.format(3.14159, decimals = 2)
        assertEquals("3.14", out.text)
    }

    /** 正例：HALF_UP 中位远离零，2.5 → 3。 */
    @Test
    fun halfUpRoundsAwayFromZero() {
        val out = NumFmtCore2.format(2.5, decimals = 0, mode = RoundMode2.HALF_UP)
        assertEquals("3", out.text)
    }

    /** 正例：HALF_EVEN 中位靠偶数，2.5 → 2，3.5 → 4。 */
    @Test
    fun halfEvenRoundsToEven() {
        assertEquals("2", NumFmtCore2.format(2.5, decimals = 0, mode = RoundMode2.HALF_EVEN).text)
        assertEquals("4", NumFmtCore2.format(3.5, decimals = 0, mode = RoundMode2.HALF_EVEN).text)
    }

    /** 正例：DOWN 向零截断，2.9 → 2。 */
    @Test
    fun downTruncatesTowardZero() {
        val out = NumFmtCore2.format(2.9, decimals = 0, mode = RoundMode2.DOWN)
        assertEquals("2", out.text)
    }

    /** 正例：UP 远离零进一，2.1 → 3。 */
    @Test
    fun upRoundsAwayFromZero() {
        val out = NumFmtCore2.format(2.1, decimals = 0, mode = RoundMode2.UP)
        assertEquals("3", out.text)
    }

    /** 边界：分组宽度 4，123456789 → 1,2345,6789（万级分组）。 */
    @Test
    fun groupWidthFour() {
        val out = NumFmtCore2.format(123456789.0, decimals = 0, groupWidth = 4)
        assertEquals("1,2345,6789", out.text)
    }

    /** 正例：自定义分组符与小数点，1234.56 → 1.234,56。 */
    @Test
    fun customSeparators() {
        val out = NumFmtCore2.format(1234.56, decimals = 2, groupSep = '.', decimalSep = ',')
        assertEquals("1.234,56", out.text)
    }

    /** 正例：科学计数 1234567，两位小数 → 1.23e6。 */
    @Test
    fun scientificNotation() {
        val out = NumFmtCore2.format(1234567.0, decimals = 2, scientific = true)
        assertEquals("1.23e6", out.text)
    }

    /** 正例：负数带符号分组，-1234.5 → -1,234.50。 */
    @Test
    fun negativeWithGrouping() {
        val out = NumFmtCore2.format(-1234.5, decimals = 2)
        assertEquals("-1,234.50", out.text)
    }

    /** 边界：零补尾随零，0 → 0.00。 */
    @Test
    fun zeroPaddedToDecimals() {
        val out = NumFmtCore2.format(0.0, decimals = 2)
        assertEquals("0.00", out.text)
    }

    /** 边界：小数位 0，整数千分位 1000 → 1,000。 */
    @Test
    fun decimalsZeroThousand() {
        val out = NumFmtCore2.format(1000.0, decimals = 0)
        assertEquals("1,000", out.text)
    }

    /** 推定：分组宽度 <1 推定回默认 3 位，标 ASSUMED。 */
    @Test
    fun invalidWidthFallsBackAssumed() {
        val out = NumFmtCore2.format(1234.0, decimals = 0, groupWidth = 0)
        assertEquals(FmtMark2.ASSUMED, out.mark)
        assertEquals("1,234", out.text)
    }

    /** 非法：NaN、正负无穷、负小数位均判 INVALID，text 为 null。 */
    @Test
    fun nonFiniteAndNegativeDecimalsInvalid() {
        val nan = NumFmtCore2.format(Double.NaN, decimals = 2)
        assertEquals(FmtMark2.INVALID, nan.mark)
        assertNull(nan.text)

        val inf = NumFmtCore2.format(Double.POSITIVE_INFINITY, decimals = 2)
        assertEquals(FmtMark2.INVALID, inf.mark)

        val negDecimals = NumFmtCore2.format(1.0, decimals = -1)
        assertEquals(FmtMark2.INVALID, negDecimals.mark)
    }

    /** 统计：普通 / 科学计数 / 非法三条支路分项对账。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = NumFmtStats2Recorder()
        recorder.record(NumFmtCore2.format(1234567.0, decimals = 0), scientific = false)
        recorder.record(NumFmtCore2.format(1234567.0, decimals = 2, scientific = true), scientific = true)
        recorder.record(NumFmtCore2.format(Double.NaN, decimals = 2), scientific = false)
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(2, stats.formattedCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.scientificCount)
        assertEquals(0, NumFmtStats2.Empty.assumedCount)
    }
}
