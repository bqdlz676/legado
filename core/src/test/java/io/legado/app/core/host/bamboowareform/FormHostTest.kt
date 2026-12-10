package io.legado.app.core.host.bamboowareform

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 器形形制测试：覆盖正常几何、边界值、非法入参、幂等与空态统计。
 * 口径：厘米；断言数值时留足浮点容差。
 */
class FormHostTest {

    private fun sample() = FormInput(
        topDiameter = 30.0,
        bottomDiameter = 20.0,
        height = 25.0,
        stripSpacing = 0.5
    )

    @Test
    fun `正常圆台侧面积与用料均为正值`() {
        val result = FormHost.compute(sample())
        assertTrue(result.valid)
        assertTrue(result.lateralArea > 0.0)
        assertTrue(result.stripTotalLength > 0.0)
        assertTrue(result.slantLength > 0.0)
    }

    @Test
    fun `器高增大篾条总长随之增大`() {
        val short = FormHost.compute(sample())
        val tall = FormHost.compute(sample().copy(height = 40.0))
        assertTrue(tall.stripTotalLength > short.stripTotalLength)
    }

    @Test
    fun `上宽下窄收口曲率为正`() {
        val result = FormHost.compute(sample())
        assertTrue(result.rimCurvature > 0.0)
    }

    @Test
    fun `直筒上下同径收口曲率记零`() {
        val input = sample().copy(topDiameter = 20.0, bottomDiameter = 20.0)
        val result = FormHost.compute(input)
        assertEquals(0.0, result.rimCurvature, 1e-9)
    }

    @Test
    fun `口径为 NaN 返回 F101 不抛异常`() {
        val result = FormHost.compute(sample().copy(topDiameter = Double.NaN))
        assertEquals(false, result.valid)
        assertEquals("F101", result.errorCode)
    }

    @Test
    fun `底径为 NaN 返回 F102`() {
        val result = FormHost.compute(sample().copy(bottomDiameter = Double.NaN))
        assertEquals("F102", result.errorCode)
    }

    @Test
    fun `高为 NaN 返回 F103`() {
        val result = FormHost.compute(sample().copy(height = Double.NaN))
        assertEquals("F103", result.errorCode)
    }

    @Test
    fun `篾距为 NaN 返回 F104`() {
        val result = FormHost.compute(sample().copy(stripSpacing = Double.NaN))
        assertEquals("F104", result.errorCode)
    }

    @Test
    fun `口径低于下限返回 F105`() {
        val result = FormHost.compute(sample().copy(topDiameter = -1.0))
        assertEquals("F105", result.errorCode)
    }

    @Test
    fun `高超出上限返回 F107`() {
        val result = FormHost.compute(sample().copy(height = 2e4))
        assertEquals("F107", result.errorCode)
    }

    @Test
    fun `篾距为零被区间闸拦下返回 F108`() {
        val result = FormHost.compute(sample().copy(stripSpacing = 0.0))
        assertEquals("F108", result.errorCode)
        assertEquals(0.0, result.wrapCount, 1e-9)
    }

    @Test
    fun `下限边界值可通过校验`() {
        val input = FormInput(
            topDiameter = FormHost.DIM_MIN,
            bottomDiameter = FormHost.DIM_MIN,
            height = FormHost.HEIGHT_MIN,
            stripSpacing = FormHost.SPACING_MIN
        )
        assertTrue(FormHost.compute(input).valid)
    }

    @Test
    fun `上限边界值可通过校验`() {
        val input = FormInput(
            topDiameter = FormHost.DIM_MAX,
            bottomDiameter = FormHost.DIM_MAX,
            height = FormHost.HEIGHT_MAX,
            stripSpacing = FormHost.SPACING_MAX
        )
        assertTrue(FormHost.compute(input).valid)
    }

    @Test
    fun `同一输入两次计算结果幂等一致`() {
        val first = FormHost.compute(sample())
        val second = FormHost.compute(sample())
        assertEquals(first.lateralArea, second.lateralArea, 1e-9)
        assertEquals(first.stripTotalLength, second.stripTotalLength, 1e-9)
    }

    @Test
    fun `非法入参整条链路不抛异常`() {
        val bad = FormInput(Double.NaN, Double.NEGATIVE_INFINITY, -3.0, 0.0)
        val caught = runCatching { FormHost.compute(bad) }
        assertTrue(caught.isSuccess)
        assertNotNull(caught.getOrNull())
    }

    @Test
    fun `汇总统计区分有效与无效条目`() {
        val valid = FormHost.compute(sample())
        val invalid = FormHost.compute(sample().copy(height = -1.0))
        val summary = FormStats.summarize(listOf(valid, invalid))
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.invalidCount)
    }

    @Test
    fun `空清单汇总返回零值不抛异常`() {
        val summary = FormStats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.meanArea, 1e-9)
    }

    @Test
    fun `按面积排序大面积居前`() {
        val small = FormHost.compute(sample().copy(height = 10.0))
        val large = FormHost.compute(sample().copy(height = 40.0))
        val ranked = FormStats.rankByArea(listOf(small, large))
        assertEquals(large.lateralArea, ranked.first().lateralArea, 1e-9)
    }

    @Test
    fun `validate 合法过闸 NaN 口径落 F101`() {
        assertEquals(FormErrorCode.OK, FormHost.validate(sample()))
        assertEquals(FormErrorCode.NON_FINITE_TOP, FormHost.validate(sample().copy(topDiameter = Double.NaN)))
    }

    @Test
    fun `cmToInch 厘米折算英寸非正归零`() {
        assertEquals(1.0, FormHost.cmToInch(2.54), 1e-9)
        assertEquals(0.0, FormHost.cmToInch(0.0), 1e-9)
        assertEquals(0.0, FormHost.cmToInch(-3.0), 1e-9)
    }

    @Test
    fun `materialDensity 侧面积除以横篾总长非法归零`() {
        val r = FormHost.compute(sample())
        assertEquals(r.lateralArea / r.stripTotalLength, FormHost.materialDensity(r), 1e-9)
        val bad = FormHost.compute(sample().copy(height = -1.0))
        assertEquals(0.0, FormHost.materialDensity(bad), 1e-9)
    }

    @Test
    fun `describe 成形带侧面积非法带原因`() {
        val r = FormHost.compute(sample())
        assertTrue(FormHost.describe(r).contains("侧面积"))
        val bad = FormHost.compute(sample().copy(height = -1.0))
        assertTrue(FormHost.describe(bad).contains("高超出上下限"))
    }

    @Test
    fun `stripLengthDelta 有效相减非法退化为绝对值`() {
        val a = FormHost.compute(sample())
        val b = FormHost.compute(sample().copy(height = 40.0))
        assertEquals(a.stripTotalLength - b.stripTotalLength, FormHost.stripLengthDelta(a, b), 1e-9)
        val bad = FormHost.compute(sample().copy(height = -1.0))
        assertEquals(abs(a.stripTotalLength), FormHost.stripLengthDelta(a, bad), 1e-9)
    }

    @Test
    fun `容积收分比与稳定性注记落值`() {
        val r = FormHost.compute(sample())
        assertTrue(r.volume > 0.0)
        assertEquals(1.5, r.taperRatio, 1e-9)
        assertTrue(r.stabilityNote.contains("稳定区间"))
    }

    @Test
    fun `汇总均值极值占比容积圈数与收口筛选`() {
        val valid = FormHost.compute(sample())
        val invalid = FormHost.compute(sample().copy(height = -1.0))
        val summary = FormStats.summarize(listOf(valid, invalid))
        assertEquals(1, summary.validCount)
        assertEquals(valid.lateralArea, summary.meanArea, 1e-9)
        assertEquals(valid.stripTotalLength, summary.meanStripLength, 1e-9)
        assertEquals(0.0, summary.curvatureSpread, 1e-9)
        assertEquals(valid.stripTotalLength, summary.longestStrip, 1e-9)
        assertEquals(0.5, summary.validRatio, 1e-9)
        assertEquals(valid.volume, summary.volumeSum, 1e-9)
        assertEquals(50.0, summary.meanWrap, 1e-9)
        assertEquals(0.0, summary.areaSpread, 1e-9)
        assertEquals(valid.lateralArea, FormStats.medianArea(listOf(valid, invalid)), 1e-9)
        val range = FormStats.areaRange(listOf(valid, invalid))
        assertEquals(valid.lateralArea, range.first, 1e-9)
        assertEquals(valid.lateralArea, range.second, 1e-9)
        val upWide = FormStats.filterByTaper(listOf(valid, invalid), FormStats.TaperKind.UP_WIDE)
        assertEquals(1, upWide.size)
        assertEquals(0, FormStats.filterByTaper(listOf(valid, invalid), FormStats.TaperKind.DOWN_WIDE).size)
    }

    @Test
    fun `narrow top wide bottom curvature negative`() {
        val mouth = FormHost.compute(FormInput(topDiameter = 20.0, bottomDiameter = 30.0, height = 25.0, stripSpacing = 0.5))
        assertTrue(mouth.rimCurvature < 0.0)
    }

    @Test
    fun `taper ratio above one point six notes unstable base`() {
        val slim = FormHost.compute(FormInput(topDiameter = 30.0, bottomDiameter = 15.0, height = 25.0, stripSpacing = 0.5))
        assertEquals(2.0, slim.taperRatio, 1e-9)
        assertTrue(slim.stabilityNote.contains("偏窄"))
        assertFalse(slim.stabilityNote.contains("稳定区间"))
    }
}
