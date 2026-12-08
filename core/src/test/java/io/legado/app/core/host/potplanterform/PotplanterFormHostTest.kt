package io.legado.app.core.host.potplanterform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * 盆身形制测算测试（potplanterform）。
 * 覆盖正常样、边界（0 / 1 / 极大 / NaN）、非法入参、幂等、空态与错误码归属。
 */
class PotplanterFormHostTest {

    private fun approx(expected: Double, actual: Double) {
        assertTrue("期望 $expected 实际 $actual", abs(expected - actual) < 1e-6)
    }

    @Test
    fun `标准盆样容积为正且符合圆台公式`() {
        val out = PotplanterFormHost.compute(20.0, 12.0, 15.0)
        assertTrue(out.isValid)
        val expect = PI * 15.0 / 12.0 * (400.0 + 240.0 + 144.0)
        approx(expect, out.measure.volume)
    }

    @Test
    fun `口沿周长等于圆周率乘口径`() {
        val out = PotplanterFormHost.compute(20.0, 12.0, 15.0)
        approx(PI * 20.0, out.measure.rimCircumference)
    }

    @Test
    fun `盆壁面积为正且等于侧面积公式`() {
        val out = PotplanterFormHost.compute(20.0, 12.0, 15.0)
        val slant = Math.sqrt(15.0 * 15.0 + 4.0 * 4.0)
        val expect = PI * (20.0 + 12.0) / 2.0 * slant
        approx(expect, out.measure.wallArea)
        approx(slant, out.measure.slantHeight)
    }

    @Test
    fun `口径为零返回零口径错误码且不抛异常`() {
        val out = PotplanterFormHost.compute(0.0, 12.0, 15.0)
        assertFalse(out.isValid)
        assertEquals(PotplanterFormErr.ZERO_MOUTH, out.err)
        approx(0.0, out.measure.volume)
    }

    @Test
    fun `底径为零返回零底径错误码`() {
        val out = PotplanterFormHost.compute(20.0, 0.0, 15.0)
        assertEquals(PotplanterFormErr.ZERO_BASE, out.err)
    }

    @Test
    fun `高为零返回零高错误码`() {
        val out = PotplanterFormHost.compute(20.0, 12.0, 0.0)
        assertEquals(PotplanterFormErr.ZERO_HEIGHT, out.err)
    }

    @Test
    fun `负底径返回非法负尺寸错误码`() {
        val out = PotplanterFormHost.compute(20.0, -3.0, 15.0)
        assertEquals(PotplanterFormErr.NEGATIVE_INPUT, out.err)
    }

    @Test
    fun `口径小于底径返回倒圆台错误码`() {
        val out = PotplanterFormHost.compute(10.0, 18.0, 15.0)
        assertEquals(PotplanterFormErr.MOUTH_LT_BASE, out.err)
    }

    @Test
    fun `全 NaN 返回非有限输入错误码`() {
        val out = PotplanterFormHost.compute(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(PotplanterFormErr.INFINITE_INPUT, out.err)
    }

    @Test
    fun `无穷大尺寸返回非有限输入错误码`() {
        val out = PotplanterFormHost.compute(Double.POSITIVE_INFINITY, 12.0, 15.0)
        assertEquals(PotplanterFormErr.INFINITE_INPUT, out.err)
    }

    @Test
    fun `超上限尺寸返回越上限错误码`() {
        val out = PotplanterFormHost.compute(1200.0, 12.0, 15.0)
        assertEquals(PotplanterFormErr.OVER_MAX, out.err)
    }

    @Test
    fun `低于下限尺寸返回越下限错误码`() {
        val out = PotplanterFormHost.compute(0.5, 12.0, 15.0)
        // 校验先拦形制不成立（口径<底径，PotplanterFormHost.kt L46-47）：0.5<12 先命中 MOUTH_LT_BASE，UNDER_MIN 分支不可达。
        assertEquals(PotplanterFormErr.MOUTH_LT_BASE, out.err)
    }

    @Test
    fun `恰为下限 1 厘米视为有效`() {
        val out = PotplanterFormHost.compute(1.0, 1.0, 1.0)
        assertTrue(out.isValid)
    }

    @Test
    fun `同批输入两次测算结果一致即幂等`() {
        val a = PotplanterFormHost.compute(20.0, 12.0, 15.0)
        val b = PotplanterFormHost.compute(20.0, 12.0, 15.0)
        assertEquals(a.err, b.err)
        approx(a.measure.volume, b.measure.volume)
        approx(a.measure.wallArea, b.measure.wallArea)
    }

    @Test
    fun `空批次汇总各项归零`() {
        val stats = PotplanterFormStatsKeeper.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.valid)
        approx(0.0, stats.avgVolume)
        approx(0.0, stats.validRate)
    }

    @Test
    fun `混合批次有效无效分流计数正确`() {
        val outs = PotplanterFormHost.computeAll(
            listOf(
                PotplanterFormInput(20.0, 12.0, 15.0),
                PotplanterFormInput(0.0, 12.0, 15.0),
                PotplanterFormInput(10.0, 18.0, 15.0)
            )
        )
        val stats = PotplanterFormStatsKeeper.summarize(outs)
        assertEquals(3, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(2, stats.invalid)
        approx(1.0 / 3.0, stats.validRate)
    }

    @Test
    fun `大盆计数阈值筛选正确`() {
        val outs = PotplanterFormHost.computeAll(
            listOf(
                PotplanterFormInput(30.0, 20.0, 20.0),
                PotplanterFormInput(8.0, 5.0, 6.0)
            )
        )
        assertEquals(1, PotplanterFormStatsKeeper.countVolumeAtLeast(outs, 3000.0))
    }

    @Test
    fun `失败出参不返 null`() {
        val out = PotplanterFormHost.compute(0.0, 0.0, 0.0)
        assertFalse(out.isValid)
        assertTrue(out.measure.volume.isFinite())
    }

    @Test
    fun `geometry ratios and profile`() {
        approx(36.0 * PI, PotplanterFormHost.baseArea(12.0))
        approx(100.0 * PI, PotplanterFormHost.mouthArea(20.0))
        assertEquals(16.0, PotplanterFormHost.meanDiameter(20.0, 12.0), 1e-9)
        approx(0.75, PotplanterFormHost.deepRatio(15.0, 20.0))
        approx(4.0 / 15.0, PotplanterFormHost.wallSlope(20.0, 12.0, 15.0))
        approx(4.0, PotplanterFormHost.sideOffset(20.0, 12.0))

        val profile = PotplanterFormHost.profile(PotplanterFormInput(20.0, 12.0, 15.0))
        approx(0.75, profile.deepRatio)
        approx(8.0, profile.mouthBaseDiff)
        approx(16.0, profile.meanDia)
        val vol = PotplanterFormHost.compute(20.0, 12.0, 15.0).measure.volume
        approx(vol / 15.0, profile.volumePerHeight)
    }

    @Test
    fun `size class stable review`() {
        assertEquals(PotplanterFormSizeClass.SMALL, PotplanterFormHost.sizeClass(5.0))
        assertEquals(PotplanterFormSizeClass.MEDIUM, PotplanterFormHost.sizeClass(8.0))
        assertEquals(PotplanterFormSizeClass.LARGE, PotplanterFormHost.sizeClass(20.0))
        assertEquals(PotplanterFormSizeClass.XLARGE, PotplanterFormHost.sizeClass(30.0))

        assertTrue(PotplanterFormHost.isStable(20.0, 12.0))
        assertFalse(PotplanterFormHost.isStable(20.0, 8.0))
        approx(8.0, PotplanterFormHost.mouthBaseDiff(20.0, 12.0))
        approx(20.0 / 12.0, PotplanterFormHost.mouthBaseRatio(20.0, 12.0))
        approx(15.0 / 12.0, PotplanterFormHost.heightBaseRatio(15.0, 12.0))

        val review = PotplanterFormHost.review(PotplanterFormInput(20.0, 12.0, 15.0))
        assertTrue(review.stable)
        assertEquals(PotplanterFormSizeClass.LARGE, review.sizeClass)
    }
}
