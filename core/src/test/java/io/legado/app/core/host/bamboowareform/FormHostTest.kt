package io.legado.app.core.host.bamboowareform

import org.junit.Assert.assertEquals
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
}
