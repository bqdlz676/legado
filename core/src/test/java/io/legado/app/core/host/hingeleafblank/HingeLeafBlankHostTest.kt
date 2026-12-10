package io.legado.app.core.host.hingeleafblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绕开木作—六种兜底 Host 单测（JUnit4）。
 * 覆盖：六类异常归类、合法直通、非空确定性、归一化有限、钳制边界与汇总口径。
 */
class HingeLeafBlankHostTest {

    private fun guard(length: Double, width: Double, height: Double, thickness: Double) =
        HingeLeafBlankHost.guard(HingeLeafBlankInput(length, width, height, thickness))

    @Test
    fun `空箱体归类为 EMPTY 并回填默认形制`() {
        val r = guard(0.0, 0.0, 0.0, 0.0)
        assertEquals(HingeLeafBlankCategory.EMPTY, r.category)
        assertEquals(HingeLeafBlankResult.ERR_EMPTY, r.errorCode)
        assertEquals(HingeLeafBlankHost.DEFAULT_LENGTH, r.normalizedLength, 1e-9)
        assertTrue(r.clamped)
    }

    @Test
    fun `零板厚归类为 ZERO_THICKNESS 并回填默认板厚`() {
        val r = guard(10.0, 8.0, 6.0, 0.0)
        assertEquals(HingeLeafBlankCategory.ZERO_THICKNESS, r.category)
        assertEquals(HingeLeafBlankResult.ERR_ZERO_THICKNESS, r.errorCode)
        assertEquals(HingeLeafBlankHost.DEFAULT_THICKNESS, r.normalizedThickness, 1e-9)
    }

    @Test
    fun `负箱长归类为 NEGATIVE_LENGTH`() {
        val r = guard(-5.0, 8.0, 6.0, 1.0)
        assertEquals(HingeLeafBlankCategory.NEGATIVE_LENGTH, r.category)
        assertEquals(HingeLeafBlankResult.ERR_NEGATIVE_LENGTH, r.errorCode)
    }

    @Test
    fun `参数全 NaN 归类为 ALL_NAN`() {
        val r = guard(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(HingeLeafBlankCategory.ALL_NAN, r.category)
        assertEquals(HingeLeafBlankResult.ERR_ALL_NAN, r.errorCode)
    }

    @Test
    fun `极巨参数归类为 OVERSIZE 并钳到上限`() {
        val r = guard(HingeLeafBlankHost.MAX_DIM + 100.0, 8.0, 6.0, 1.0)
        assertEquals(HingeLeafBlankCategory.OVERSIZE, r.category)
        assertEquals(HingeLeafBlankResult.ERR_OVERSIZE, r.errorCode)
        assertEquals(HingeLeafBlankHost.MAX_DIM, r.normalizedLength, 1e-9)
    }

    @Test
    fun `极微参数归类为 UNDERSIZE 并钳到下限`() {
        val r = guard(0.2, 8.0, 6.0, 1.0)
        assertEquals(HingeLeafBlankCategory.UNDERSIZE, r.category)
        assertEquals(HingeLeafBlankResult.ERR_UNDERSIZE, r.errorCode)
        assertEquals(HingeLeafBlankHost.MIN_DIM, r.normalizedLength, 1e-9)
    }

    @Test
    fun `合法参数归类为 VALID 直通`() {
        val r = guard(10.0, 8.0, 6.0, 1.0)
        assertEquals(HingeLeafBlankCategory.VALID, r.category)
        assertEquals(HingeLeafBlankResult.OK, r.errorCode)
        assertTrue(r.ok)
        assertFalse(r.clamped)
    }

    @Test
    fun `兜底结果对象永不为 null`() {
        val r = guard(Double.NaN, 0.0, -3.0, 0.0)
        assertNotNull(r)
        assertNotNull(r.message)
    }

    @Test
    fun `全 NaN 兜底流程不抛异常并返回确定对象`() {
        val r = guard(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertNotNull(r)
        assertEquals(HingeLeafBlankCategory.ALL_NAN, r.category)
    }

    @Test
    fun `同一输入两次兜底结果一致确定性`() {
        val input = HingeLeafBlankInput(-4.0, 0.0, Double.NaN, 0.0)
        assertEquals(HingeLeafBlankHost.guard(input), HingeLeafBlankHost.guard(input))
    }

    @Test
    fun `归一化后四项数值全部有限`() {
        val r = guard(Double.NaN, -8.0, 0.0, Double.POSITIVE_INFINITY)
        assertTrue(r.normalizedLength.isFinite())
        assertTrue(r.normalizedWidth.isFinite())
        assertTrue(r.normalizedHeight.isFinite())
        assertTrue(r.normalizedThickness.isFinite())
    }

    @Test
    fun `负箱长取绝对值后落在合法区间内`() {
        val r = guard(-5.0, 8.0, 6.0, 1.0)
        assertEquals(5.0, r.normalizedLength, 1e-9)
        assertTrue(r.normalizedLength >= HingeLeafBlankHost.MIN_DIM)
        assertTrue(r.normalizedLength <= HingeLeafBlankHost.MAX_DIM)
    }

    @Test
    fun `极巨板厚钳到板厚上限`() {
        val r = guard(10.0, 8.0, 6.0, HingeLeafBlankHost.MAX_THICKNESS + 5.0)
        assertEquals(HingeLeafBlankCategory.OVERSIZE, r.category)
        assertEquals(HingeLeafBlankHost.MAX_THICKNESS, r.normalizedThickness, 1e-9)
    }

    @Test
    fun `极微板厚钳到板厚下限`() {
        val r = guard(10.0, 8.0, 6.0, 0.01)
        assertEquals(HingeLeafBlankCategory.UNDERSIZE, r.category)
        assertEquals(HingeLeafBlankHost.MIN_THICKNESS, r.normalizedThickness, 1e-9)
    }

    @Test
    fun `汇总按类别计数并统计回填条数`() {
        val results = listOf(
            guard(0.0, 0.0, 0.0, 0.0),
            guard(10.0, 8.0, 6.0, 1.0),
            guard(-5.0, 8.0, 6.0, 1.0)
        )
        val s = HingeLeafBlankStats.summarize(results)
        assertEquals(3, s.sampleCount)
        assertEquals(1, s.validCount)
        assertEquals(2, s.recoveredCount)
        assertEquals(1, HingeLeafBlankStats.countOfCategory(results, HingeLeafBlankCategory.EMPTY))
        assertEquals(1, HingeLeafBlankStats.countOfCategory(results, HingeLeafBlankCategory.NEGATIVE_LENGTH))
    }

    @Test
    fun `空列表汇总返回零值不抛异常`() {
        val s = HingeLeafBlankStats.summarize(emptyList())
        assertEquals(0, s.sampleCount)
        assertTrue(s.categoryCounts.isEmpty())
        assertTrue(HingeLeafBlankStats.allFinite(emptyList()))
    }

    // 对账 · 回填率与直通率：两条兜底、一条合法直通，占比各三分之二与三分之一。
    @Test
    fun `recovery and valid ratios`() {
        val results = listOf(
            guard(0.0, 0.0, 0.0, 0.0),
            guard(10.0, 8.0, 6.0, 1.0),
            guard(-5.0, 8.0, 6.0, 1.0)
        )
        assertEquals(2.0 / 3.0, HingeLeafBlankStats.recoveryRatio(results), 1e-9)
        assertEquals(1.0 / 3.0, HingeLeafBlankStats.validRatio(results), 1e-9)
        assertEquals(2, HingeLeafBlankStats.clampedCount(results))
        assertEquals(1, HingeLeafBlankStats.validCount(results))
    }

    // 对账 · 最常见类别：两条空箱体归一类；类别存在性回查。
    @Test
    fun `most frequent category and presence`() {
        val results = listOf(
            guard(0.0, 0.0, 0.0, 0.0),
            guard(0.0, 0.0, 0.0, 0.0),
            guard(10.0, 8.0, 6.0, 1.0)
        )
        assertEquals(HingeLeafBlankCategory.EMPTY, HingeLeafBlankStats.mostFrequentCategory(results))
        assertTrue(HingeLeafBlankStats.hasCategory(results, HingeLeafBlankCategory.VALID))
    }
}
