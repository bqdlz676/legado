package io.legado.app.core.host.shedform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.tan

/**
 * 仓廒形制测算 Host 验收：覆盖正常、边界、非法入参、幂等、对比、区间与空态汇总。
 * 为什么双写几何期望值：关键数字在测试里按公式重算一遍，防止 Host 口径漂移。
 */
class ShedformHostTest {

    private val host = ShedformHost()

    @Test
    fun `正常入参测算出正容积与储量`() {
        val result = host.analyze(10.0, 6.0, 30.0)
        assertEquals(FormErrorCode.OK, result.code)
        assertNotNull(result.measure)
        assertTrue(result.measure!!.totalVolumeM3 > 0.0)
        assertTrue(result.measure!!.effectiveReserveKg > 0.0)
    }

    @Test
    fun `底面积等于长乘宽`() {
        val result = host.analyze(10.0, 6.0, 30.0)
        assertEquals(60.0, result.measure!!.floorAreaM2, 1e-9)
    }

    @Test
    fun `堆高等于短边一半乘正切`() {
        val result = host.analyze(10.0, 6.0, 30.0)
        val expected = 3.0 * tan(Math.toRadians(30.0))
        assertEquals(expected, result.measure!!.pileHeightM, 1e-6)
    }

    @Test
    fun `零锥角判为坏角度`() {
        val result = host.analyze(10.0, 6.0, 0.0)
        assertEquals(FormErrorCode.BAD_ANGLE, result.code)
        assertNull(result.measure)
    }

    @Test
    fun `九十度锥角判为坏角度`() {
        val result = host.analyze(10.0, 6.0, 90.0)
        assertEquals(FormErrorCode.BAD_ANGLE, result.code)
    }

    @Test
    fun `负长判为负尺寸`() {
        val result = host.analyze(-4.0, 6.0, 30.0)
        assertEquals(FormErrorCode.NEGATIVE_DIM, result.code)
    }

    @Test
    fun `零宽判为空宽`() {
        val result = host.analyze(10.0, 0.0, 30.0)
        assertEquals(FormErrorCode.EMPTY_WIDTH, result.code)
    }

    @Test
    fun `长为 NaN 判为非有限`() {
        val result = host.analyze(Double.NaN, 6.0, 30.0)
        assertEquals(FormErrorCode.NOT_FINITE, result.code)
    }

    @Test
    fun `锥角为无穷大判为非有限`() {
        val result = host.analyze(10.0, 6.0, Double.POSITIVE_INFINITY)
        assertEquals(FormErrorCode.NOT_FINITE, result.code)
    }

    @Test
    fun `极巨长判为越界`() {
        val result = host.analyze(2.0e7, 6.0, 30.0)
        assertEquals(FormErrorCode.OUT_OF_RANGE, result.code)
    }

    @Test
    fun `极微有效尺寸仍可测算`() {
        val result = host.analyze(0.01, 0.01, 30.0)
        assertEquals(FormErrorCode.OK, result.code)
        assertTrue(result.measure!!.floorAreaM2 > 0.0)
    }

    // 手算：锥角安全上限 MAX_ANGLE=89.999，判定 `>MAX_ANGLE` 才拒；等值合法，
    // 紧邻外 89.9995>89.999 判 BAD_ANGLE（仍小于 90，走陡角分支）。
    @Test
    fun `锥角恰在安全上限合法紧邻外判坏角度`() {
        val ok = host.analyze(10.0, 6.0, MAX_ANGLE)
        assertEquals(FormErrorCode.OK, ok.code)
        val bad = host.analyze(10.0, 6.0, 89.9995)
        assertEquals(FormErrorCode.BAD_ANGLE, bad.code)
    }

    // 手算：尺寸安全上限 MAX_DIMENSION=1.0e6，判定 `>MAX_DIMENSION` 才越界；
    // 等值合法，紧邻外 1000001.0>1.0e6 判 OUT_OF_RANGE。
    @Test
    fun `尺寸恰在安全上限合法紧邻外判越界`() {
        val ok = host.analyze(MAX_DIMENSION, 6.0, 30.0)
        assertEquals(FormErrorCode.OK, ok.code)
        val bad = host.analyze(MAX_DIMENSION + 1.0, 6.0, 30.0)
        assertEquals(FormErrorCode.OUT_OF_RANGE, bad.code)
    }

    @Test
    fun `同一入参两次测算结果一致即幂等`() {
        val first = host.analyze(8.0, 5.0, 25.0)
        val second = host.analyze(8.0, 5.0, 25.0)
        assertEquals(first.measure!!.totalVolumeM3, second.measure!!.totalVolumeM3, 1e-9)
        assertEquals(first.measure!!.effectiveReserveKg, second.measure!!.effectiveReserveKg, 1e-9)
    }

    @Test
    fun `自定义容重按比例缩放储量`() {
        val default = host.analyze(FormInput(10.0, 6.0, 30.0, bulkDensityKgPerM3 = 750.0, safetyFactor = 0.92))
        val lighter = host.analyze(FormInput(10.0, 6.0, 30.0, bulkDensityKgPerM3 = 600.0, safetyFactor = 0.92))
        val ratio = lighter.measure!!.effectiveReserveKg / default.measure!!.effectiveReserveKg
        assertEquals(600.0 / 750.0, ratio, 1e-9)
    }

    @Test
    fun `留缝系数小于一则储量被折算`() {
        val full = host.analyze(FormInput(10.0, 6.0, 30.0, bulkDensityKgPerM3 = 750.0, safetyFactor = 1.0))
        val safe = host.analyze(FormInput(10.0, 6.0, 30.0, bulkDensityKgPerM3 = 750.0, safetyFactor = 0.92))
        assertTrue(safe.measure!!.effectiveReserveKg < full.measure!!.effectiveReserveKg)
    }

    @Test
    fun `粮种预设容重参与储量换算`() {
        val wheat = host.analyze(10.0, 6.0, 30.0, GrainType.WHEAT)
        val rice = host.analyze(10.0, 6.0, 30.0, GrainType.RICE)
        assertTrue(wheat.measure!!.effectiveReserveKg > rice.measure!!.effectiveReserveKg)
    }

    @Test
    fun `两仓对比给出储量差额与方向`() {
        val big = host.analyze(12.0, 8.0, 30.0).measure!!
        val small = host.analyze(6.0, 4.0, 30.0).measure!!
        val cmp = host.compare(big, small, "大廒", "小廒")
        assertTrue(cmp.leftReserveHigher)
        assertTrue(cmp.reserveDiffKg > 0.0)
        assertTrue(cmp.volumeDiffM3 > 0.0)
    }

    @Test
    fun `同尺寸两仓对比判为持平`() {
        val a = host.analyze(8.0, 5.0, 30.0).measure!!
        val b = host.analyze(8.0, 5.0, 30.0).measure!!
        val cmp = host.compare(a, b, "甲", "乙")
        assertTrue(cmp.tie)
    }

    @Test
    fun `储量区间低高两头包裹基准储量`() {
        val m = host.analyze(10.0, 6.0, 30.0).measure!!
        val band = host.densityBand(m)
        assertTrue(band.reserveLowKg < m.effectiveReserveKg)
        assertTrue(band.reserveHighKg > m.effectiveReserveKg)
    }

    @Test
    fun `空样本汇总返回零值`() {
        val stats = ShedformStats().summarize(emptyList())
        assertEquals(0, stats.sampleCount)
        assertEquals(0.0, stats.totalReserveKg, 1e-9)
        assertNull(stats.maxReserveMeasure)
    }

    @Test
    fun `锥角越大堆高与储量越高`() {
        val shallow = host.analyze(10.0, 6.0, 20.0)
        val steep = host.analyze(10.0, 6.0, 30.0)
        assertTrue(steep.measure!!.effectiveReserveKg > shallow.measure!!.effectiveReserveKg)
    }

    @Test
    fun `吨数等于千克除以一千`() {
        val m = host.analyze(10.0, 6.0, 30.0).measure!!
        assertEquals(m.effectiveReserveKg / 1000.0, m.effectiveReserveTonnes, 1e-9)
    }

    @Test
    fun `单位库容储量等于容重乘留缝系数`() {
        val m = host.analyze(10.0, 6.0, 30.0).measure!!
        assertEquals(750.0 * 0.92, host.reservePerCubicMeter(m), 1e-9)
    }

    @Test
    fun `吨余缺按目标吨数与当前吨数之差`() {
        val m = host.analyze(10.0, 6.0, 30.0).measure!!
        assertEquals(0.0, host.tonnageGap(m, m.effectiveReserveTonnes), 1e-9)
        assertEquals(1.0, host.tonnageGap(m, m.effectiveReserveTonnes + 1.0), 1e-9)
        assertEquals(0.0, host.tonnageGap(m, -5.0), 1e-9)
        assertEquals(0.0, host.tonnageGap(m, Double.NaN), 1e-9)
    }
}
