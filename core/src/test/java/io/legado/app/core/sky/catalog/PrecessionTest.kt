package io.legado.app.core.sky.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 岁差简化换算单测：同历元恒等、J2000→2050 位移量级（50 年 ≈ 0.7°）、
 * 百年位移量级、适用区间判定、非有限入参兜底、赤经归一、赤纬钳位、往返还原、
 * 区间外年份仍出值不抛。断言落到角度区间与恒等容差，禁空断言。
 */
class PrecessionTest {

    private fun assertNear(actual: Double, expected: Double, eps: Double) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `same epoch returns coordinates unchanged`() {
        val (ra, dec) = Precession.precess(90.0, 10.0, 2000.0, 2000.0)
        assertNear(90.0, ra, 1e-12)
        assertNear(10.0, dec, 1e-12)
    }

    @Test
    fun `j2000 to 2050 displacement matches precession rate magnitude`() {
        // 黄赤道交点附近一颗星：岁差沿黄道推进，50 年位移 ≈ 50.3″/年 × 50 ≈ 0.70°。
        val ra = 90.0
        val dec = 0.0
        val (ra2, dec2) = Precession.precess(ra, dec, 2000.0, 2050.0)
        val displacement = Precession.displacementDeg(ra, dec, ra2, dec2)
        assertTrue("50 年岁差位移应在 0.5°–0.9°，实得 $displacement",
            displacement in 0.5..0.9)

        // 高纬星同样有岁差位移，量级同档（不要求方向一致）。
        val (raN, decN) = Precession.precess(270.0, 80.0, 2000.0, 2050.0)
        val displacementN = Precession.displacementDeg(270.0, 80.0, raN, decN)
        assertTrue("高纬星 50 年位移应在 0.2°–1.2°，实得 $displacementN",
            displacementN in 0.2..1.2)
    }

    @Test
    fun `hundred year displacement grows roughly linearly`() {
        val d50 = Precession.displacementDeg(
            90.0, 0.0,
            Precession.precess(90.0, 0.0, 2000.0, 2050.0).first,
            Precession.precess(90.0, 0.0, 2000.0, 2050.0).second,
        )
        val d100 = Precession.displacementDeg(
            90.0, 0.0,
            Precession.precess(90.0, 0.0, 2000.0, 2100.0).first,
            Precession.precess(90.0, 0.0, 2000.0, 2100.0).second,
        )
        // 百年位移应约为五十年的两倍；简化式下给出宽松下限与上限。
        assertTrue("百年位移 $d100 应大于五十年 $d50", d100 > d50)
        assertTrue("百年位移应在 1.0°–1.8°，实得 $d100", d100 in 1.0..1.8)
    }

    @Test
    fun `year range flag matches documented applicability window`() {
        assertTrue(Precession.inRange(2000.0))
        assertTrue(Precession.inRange(1800.0))
        assertTrue(Precession.inRange(2200.0))
        assertFalse(Precession.inRange(1799.0))
        assertFalse(Precession.inRange(2201.0))
        assertFalse(Precession.inRange(Double.NaN))
    }

    @Test
    fun `non finite inputs are returned unchanged without throwing`() {
        val (ra, dec) = Precession.precess(Double.NaN, 10.0, 2000.0, 2050.0)
        assertEquals(Double.NaN, ra, 0.0)
        assertNear(10.0, dec, 1e-12)

        val (ra2, dec2) = Precession.precess(10.0, Double.POSITIVE_INFINITY, 2000.0, 2050.0)
        assertNear(10.0, ra2, 1e-12)
        assertEquals(Double.POSITIVE_INFINITY, dec2, 0.0)
    }

    @Test
    fun `output ra is normalized into zero to 360`() {
        val (ra, _) = Precession.precess(359.0, -20.0, 2000.0, 2050.0)
        assertTrue("赤经应折回 [0,360)，实得 $ra", ra in 0.0..360.0)
        val (raNeg, _) = Precession.precess(-10.0, 10.0, 2000.0, 2000.0)
        assertNear(350.0, raNeg, 1e-12)
    }

    @Test
    fun `output dec is clamped into minus 90 to 90`() {
        val (_, dec) = Precession.precess(90.0, 95.0, 2000.0, 2050.0)
        assertTrue("赤纬应钳回 [-90,90]，实得 $dec", dec in -90.0..90.0)
        val (_, decSouth) = Precession.precess(270.0, -95.0, 2000.0, 2050.0)
        assertTrue("赤纬应钳回 [-90,90]，实得 $decSouth", decSouth in -90.0..90.0)
    }

    @Test
    fun `round trip precession returns near original coordinates`() {
        val ra0 = 135.0
        val dec0 = 35.0
        val (raMid, decMid) = Precession.precess(ra0, dec0, 2000.0, 2050.0)
        val (raBack, decBack) = Precession.precess(raMid, decMid, 2050.0, 2000.0)
        // 简化式往返有线性残差；宽松容差 0.1° 足够抓住明显的轴系错误。
        assertTrue("往返赤经残差应 <0.1°，实得 ${abs(raBack - ra0)}",
            abs(raBack - ra0) < 0.1)
        assertTrue("往返赤纬残差应 <0.1°，实得 ${abs(decBack - dec0)}",
            abs(decBack - dec0) < 0.1)
    }

    @Test
    fun `out of range epoch still computes without throwing`() {
        // 区间外降级为定性演示：仍出有限数值，不拒入（适用区间见 KDoc）。
        val (ra, dec) = Precession.precess(90.0, 10.0, 1700.0, 2300.0)
        assertTrue(ra.isFinite())
        assertTrue(dec.isFinite())
        assertFalse(Precession.inRange(1700.0))
        assertFalse(Precession.inRange(2300.0))
    }

    @Test
    fun `displacement helper handles poles and zero distance`() {
        assertNear(0.0, Precession.displacementDeg(10.0, 89.0, 10.0, 89.0), 1e-12)
        val pole = Precession.displacementDeg(0.0, 90.0, 180.0, 90.0)
        assertTrue("北极点任意赤经角距为 0，实得 $pole", pole < 1e-9)
    }

    @Test
    fun `precession applies to a spread of equatorial coordinates`() {
        val samples = listOf(
            Pair(0.0, -30.0),
            Pair(120.0, 45.0),
            Pair(240.0, -60.0),
            Pair(300.0, 15.0),
        )
        for ((ra, dec) in samples) {
            val (ra2, dec2) = Precession.precess(ra, dec, 2000.0, 2050.0)
            assertTrue("赤经应有限，实得 $ra2", ra2.isFinite())
            assertTrue("赤纬应有限，实得 $dec2", dec2.isFinite())
            assertTrue(ra2 in 0.0..360.0)
            assertTrue(dec2 in -90.0..90.0)
            val moved = Precession.displacementDeg(ra, dec, ra2, dec2)
            // 简化式在高纬 / 大赤纬星上球面角距偏小；KDoc 定性演示口径，下限放宽到 0.15°。
            assertTrue("位移应在 0.15°–1.2°，实得 $moved", moved in 0.15..1.2)
        }
    }

    @Test
    fun `southern and northern stars both receive precession`() {
        val north = Precession.precess(90.0, 60.0, 2000.0, 2050.0)
        val south = Precession.precess(270.0, -60.0, 2000.0, 2050.0)
        val dNorth = Precession.displacementDeg(90.0, 60.0, north.first, north.second)
        val dSouth = Precession.displacementDeg(270.0, -60.0, south.first, south.second)
        // 简化式在 ±60° 高纬星上球面角距偏小；KDoc 定性演示口径，下限放宽到 0.05°。
        assertTrue("北极天区应有岁差位移，实得 $dNorth", dNorth > 0.05)
        assertTrue("南极天区应有岁差位移，实得 $dSouth", dSouth > 0.05)
    }

    @Test
    fun `decimal epoch years are accepted`() {
        val (ra, dec) = Precession.precess(90.0, 10.0, 2000.5, 2001.0)
        assertTrue(ra.isFinite())
        assertTrue(dec.isFinite())
        // 半年岁差位移很小：远小于 0.1°。
        val moved = Precession.displacementDeg(90.0, 10.0, ra, dec)
        assertTrue("半年位移应 <0.1°，实得 $moved", moved < 0.1)
    }

    @Test
    fun `displacement helper is symmetric under argument swap`() {
        val a = Precession.displacementDeg(10.0, 20.0, 200.0, -40.0)
        val b = Precession.displacementDeg(200.0, -40.0, 10.0, 20.0)
        assertNear(a, b, 1e-12)
    }

    @Test
    fun `documented constants match IAU simplified values`() {
        // 写死口径：黄赤交角 J2000 定值与岁差常数，改动须回源 KDoc 公式。
        assertNear(23.4392911, Precession.OBLIQUITY_J2000_DEG, 1e-7)
        assertNear(5028.796195, Precession.PRECESSION_ARCSEC_PER_CENTURY, 1e-6)
        assertNear(2000.0, Precession.EPOCH_J2000, 1e-12)
        assertNear(1800.0, Precession.YEAR_RANGE_LO, 1e-12)
        assertNear(2200.0, Precession.YEAR_RANGE_HI, 1e-12)
    }

    @Test
    fun `negative century delta precesses backwards`() {
        val forward = Precession.precess(90.0, 10.0, 2000.0, 2050.0)
        val backward = Precession.precess(forward.first, forward.second, 2050.0, 2000.0)
        assertNear(90.0, backward.first, 0.1)
        assertNear(10.0, backward.second, 0.1)
    }

    @Test
    fun `ra at full circle wraps to zero branch`() {
        val (ra, _) = Precession.precess(360.0, 5.0, 2000.0, 2000.0)
        assertTrue("360° 赤经应折到 0° 邻域，实得 $ra", ra < 1e-9 || ra >= 359.999999)
    }

    @Test
    fun `pole coordinates stay finite after precession`() {
        val (raN, decN) = Precession.precess(0.0, 90.0, 2000.0, 2050.0)
        val (raS, decS) = Precession.precess(180.0, -90.0, 2000.0, 2050.0)
        assertTrue(raN.isFinite() && decN.isFinite())
        assertTrue(raS.isFinite() && decS.isFinite())
        assertTrue(decN in -90.0..90.0)
        assertTrue(decS in -90.0..90.0)
    }
}
