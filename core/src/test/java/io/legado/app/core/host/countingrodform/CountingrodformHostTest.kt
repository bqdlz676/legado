package io.legado.app.core.host.countingrodform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 形制包测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。 */
class CountingrodformHostTest {

    private val host = CountingrodformHost()

    private fun validInput() = FormInput(lengthMm = 120.0, diameterMm = 1.5, digits = 8)

    @Test
    fun `正常入参返回成功结果`() {
        val r = host.evaluate(validInput())
        assertTrue(r.ok)
        assertEquals(FormCode.OK, r.code)
    }

    @Test
    fun `用筹估计按九数均筹向上取整`() {
        val r = host.evaluate(validInput())
        assertEquals(26, r.rodCount)
    }

    @Test
    fun `满筹上界为位数乘五`() {
        val r = host.evaluate(validInput())
        assertEquals(40, r.maxRodCount)
    }

    @Test
    fun `稀筹下界为位数乘一`() {
        val r = host.evaluate(validInput())
        assertEquals(8, r.minRodCount)
    }

    @Test
    fun `筹束直径按等圆折算`() {
        val r = host.evaluate(validInput())
        val expected = 1.5 * kotlin.math.sqrt(26.0)
        assertEquals(expected, r.bundleDiameterMm, 1e-9)
    }

    @Test
    fun `位数上界封顶到三十六`() {
        val r = host.evaluate(validInput())
        assertEquals(FormLimits.MAX_DIGITS, r.digitUpperBound)
    }

    @Test
    fun `覆盖率为位数与上界之比`() {
        val r = host.evaluate(validInput())
        assertEquals(8.0 / 36.0, r.coverageRatio, 1e-9)
    }

    @Test
    fun `单字用筹表一到九对照`() {
        assertEquals(1, host.rodsForDigit(1))
        assertEquals(5, host.rodsForDigit(5))
        assertEquals(2, host.rodsForDigit(6))
        assertEquals(5, host.rodsForDigit(9))
    }

    @Test
    fun `每位期望筹数为二十九除九`() {
        assertEquals(29.0 / 9.0, host.expectedRodsPerDigit(), 1e-12)
    }

    @Test
    fun `筹长为零返回长度错误码`() {
        val r = host.evaluate(FormInput(0.0, 1.5, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_LENGTH, r.code)
    }

    @Test
    fun `筹径为零返回筹径错误码且不除零`() {
        val r = host.evaluate(FormInput(120.0, 0.0, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_DIAMETER, r.code)
    }

    @Test
    fun `位数为零返回位数错误码`() {
        val r = host.evaluate(FormInput(120.0, 1.5, 0))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_DIGITS, r.code)
    }

    @Test
    fun `负筹长返回长度错误码`() {
        val r = host.evaluate(FormInput(-12.0, 1.5, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_LENGTH, r.code)
    }

    @Test
    fun `NaN 筹长返回非有限错误码`() {
        val r = host.evaluate(FormInput(Double.NaN, 1.5, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.NON_FINITE, r.code)
    }

    @Test
    fun `无穷筹径返回非有限错误码`() {
        val r = host.evaluate(FormInput(120.0, Double.POSITIVE_INFINITY, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.NON_FINITE, r.code)
    }

    @Test
    fun `超上限筹长返回长度错误码`() {
        val r = host.evaluate(FormInput(400.0, 1.5, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_LENGTH, r.code)
    }

    @Test
    fun `低于下限筹径返回筹径错误码`() {
        val r = host.evaluate(FormInput(120.0, 0.02, 8))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_DIAMETER, r.code)
    }

    @Test
    fun `位数超上限返回位数错误码`() {
        val r = host.evaluate(FormInput(120.0, 1.5, 40))
        assertFalse(r.ok)
        assertEquals(FormCode.BAD_DIGITS, r.code)
    }

    @Test
    fun `束径计算遇零筹数返回零不抛异常`() {
        assertEquals(0.0, host.bundleDiameterMm(1.5, 0), 1e-12)
        assertEquals(0.0, host.bundleDiameterMm(0.0, 10), 1e-12)
    }

    @Test
    fun `位数上界遇零筹径返回零不抛异常`() {
        assertEquals(0, host.digitUpperBound(120.0, 0.0))
    }

    @Test
    fun `同一入参两次推算结果一致幂等`() {
        val first = host.evaluate(validInput())
        val second = host.evaluate(validInput())
        assertEquals(first, second)
    }

    @Test
    fun `越界结果数值字段全为零确定兜底`() {
        val r = host.evaluate(FormInput(-1.0, -1.0, -1))
        assertFalse(r.ok)
        assertEquals(0, r.rodCount)
        assertEquals(0, r.maxRodCount)
        assertEquals(0.0, r.bundleDiameterMm, 1e-12)
        assertEquals(0, r.digitUpperBound)
    }

    @Test
    fun `越界折算夹到合法档`() {
        assertEquals(FormLimits.MIN_LENGTH_MM, host.clampLength(1.0), 1e-12)
        assertEquals(FormLimits.MAX_DIAMETER_MM, host.clampDiameter(99.0), 1e-12)
    }

    @Test
    fun `单位数用筹估计向上取整`() {
        assertEquals(4, host.estimateRodCount(1))
    }

    @Test
    fun `sequence rods slot width bundle area perimeter packed`() {
        assertEquals(11, host.rodsForSequence(listOf(1, 5, 9)))
        assertEquals(1.8, host.slotWidthMm(1.5), 1e-9)
        val bundleD = 1.5 * kotlin.math.sqrt(26.0)
        val expectedArea = Math.PI * (bundleD / 2.0) * (bundleD / 2.0)
        assertEquals(expectedArea, host.bundleAreaMm2(bundleD), 1e-9)
        assertEquals(Math.PI * bundleD, host.bundlePerimeterMm(bundleD), 1e-9)
        val packed = host.packedBundleDiameterMm(1.5, 26)
        assertTrue(packed > bundleD)
    }

    @Test
    fun `estimate bundle coverage zero and warnings`() {
        val est = host.estimateBundle(1.5, 8)
        assertEquals(26, est.rods)
        assertEquals(0.0, host.coverageRatio(8, 0), 1e-9)
        assertTrue(host.warnings(validInput()).isEmpty())
        val bad = host.warnings(FormInput(0.0, 0.0, 0))
        assertTrue(bad.any { it.contains("筹长") })
    }

    @Test
    fun `stats summarize totals bands margin area`() {
        val ok = host.evaluate(validInput())
        val bad = host.evaluate(FormInput(0.0, 1.5, 8))
        val stats = CountingrodformStats().summarize(listOf(ok, bad))
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(26, stats.totalRods)
        assertEquals(8, stats.totalMinRods)
        assertEquals(40, stats.totalMaxRods)
        assertEquals(36, stats.maxDigitBound)
        assertEquals(8.0 / 36.0, stats.averageCoverage, 1e-9)
        assertEquals(1, CountingrodformStats().bandCount(stats, "粗束"))
        assertEquals(14, CountingrodformStats().maxMargin(listOf(ok)))
        val bundleD = 1.5 * kotlin.math.sqrt(26.0)
        assertEquals(bundleD, CountingrodformStats().minBundleDiameter(listOf(ok)), 1e-9)
        assertEquals(Math.PI * (bundleD / 2.0) * (bundleD / 2.0),
            CountingrodformStats().totalArea(listOf(ok)), 1e-9)
    }

    @Test
    fun `rod margin saving space and bundle bands`() {
        val ok = host.evaluate(validInput())
        assertEquals(14, CountingrodformStats().rodMargin(ok))
        assertEquals(18, CountingrodformStats().savingSpace(ok))
        assertEquals("细束", CountingrodformStats().bundleBand(1.0))
        assertEquals("中束", CountingrodformStats().bundleBand(4.0))
        assertEquals("无束", CountingrodformStats().bundleBand(0.0))
    }
}
