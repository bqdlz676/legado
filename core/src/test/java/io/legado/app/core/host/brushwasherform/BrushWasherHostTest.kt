package io.legado.app.core.host.brushwasherform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔洗形制宿主单测：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、分级归属。
 * 不依赖 Android 框架，纯 JUnit4 断言。
 */
class BrushWasherHostTest {

    @Test
    fun `合法形制返回 OK 且派生量齐备`() {
        val form = BrushWasherHost.evaluate(10.0, 6.0, 12.0)
        assertEquals(WasherErrorCode.OK, form.errorCode)
        assertTrue(form.capacityMl > 0.0)
        assertTrue(form.brushCount >= 0)
        assertTrue(form.note.isNotBlank())
    }

    @Test
    fun `容水量按圆台公式计算`() {
        val form = BrushWasherHost.evaluate(10.0, 6.0, 12.0)
        // V = π·h/12·(D口² + D口·D腹 + D腹²) = π·0.5·364 ≈ 571.77
        val expected = Math.PI * 6.0 / 12.0 * (100.0 + 120.0 + 144.0)
        assertEquals(expected, form.capacityMl, 1e-9)
    }

    @Test
    fun `腹阔于口时坡度为正`() {
        val form = BrushWasherHost.evaluate(10.0, 6.0, 12.0)
        assertTrue(form.rimSlope > 0.0)
        assertEquals(2.0 / 12.0, form.rimSlope, 1e-9)
    }

    @Test
    fun `可容笔支数向下取整`() {
        val form = BrushWasherHost.evaluate(10.0, 6.0, 12.0)
        assertEquals(71, form.brushCount)
    }

    @Test
    fun `零口径返回错误码不抛异常`() {
        val form = BrushWasherHost.evaluate(0.0, 6.0, 12.0)
        assertEquals(WasherErrorCode.INVALID_MOUTH, form.errorCode)
        assertEquals(0, form.brushCount)
    }

    @Test
    fun `负洗深返回错误码`() {
        val form = BrushWasherHost.evaluate(10.0, -3.0, 12.0)
        assertEquals(WasherErrorCode.INVALID_DEPTH, form.errorCode)
    }

    @Test
    fun `NaN 口径判定为非有限值`() {
        val form = BrushWasherHost.evaluate(Double.NaN, 6.0, 12.0)
        assertEquals(WasherErrorCode.NON_FINITE, form.errorCode)
    }

    @Test
    fun `无穷大腹径判定为非有限值`() {
        val form = BrushWasherHost.evaluate(10.0, 6.0, Double.POSITIVE_INFINITY)
        assertEquals(WasherErrorCode.NON_FINITE, form.errorCode)
    }

    @Test
    fun `口径超上限返回量程越界`() {
        val form = BrushWasherHost.evaluate(35.0, 6.0, 38.0)
        assertEquals(WasherErrorCode.OUT_OF_RANGE, form.errorCode)
    }

    @Test
    fun `腹径窄于口径判定为形制关系非法`() {
        val form = BrushWasherHost.evaluate(12.0, 6.0, 10.0)
        assertEquals(WasherErrorCode.INVALID_RELATION, form.errorCode)
    }

    @Test
    fun `洗深低于下限返回量程越界`() {
        val form = BrushWasherHost.evaluate(10.0, 0.1, 12.0)
        assertEquals(WasherErrorCode.OUT_OF_RANGE, form.errorCode)
    }

    @Test
    fun `重复同参结果幂等一致`() {
        val first = BrushWasherHost.evaluate(9.0, 5.0, 11.0)
        val second = BrushWasherHost.evaluate(9.0, 5.0, 11.0)
        assertEquals(first, second)
    }

    @Test
    fun `空列表统计返回零值确定对象`() {
        val stats = BrushWasherStats.summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0.0, stats.averageCapacityMl, 1e-9)
        assertEquals(0, stats.maxBrushCount)
    }

    @Test
    fun `合法条目聚合容水量与笔数`() {
        val forms = listOf(
            BrushWasherHost.evaluate(10.0, 6.0, 12.0),
            BrushWasherHost.evaluate(8.0, 4.0, 10.0)
        )
        val stats = BrushWasherStats.summarize(forms)
        assertEquals(2, stats.validCount)
        assertEquals(0, stats.invalidCount)
        assertTrue(stats.totalCapacityMl > 0.0)
        assertTrue(stats.maxBrushCount >= 0)
    }

    @Test
    fun `非法条目只留痕不进入聚合`() {
        val forms = listOf(
            BrushWasherHost.evaluate(0.0, 6.0, 12.0),
            BrushWasherHost.evaluate(10.0, 6.0, 12.0)
        )
        val stats = BrushWasherStats.summarize(forms)
        assertEquals(2, stats.totalCount)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `中洗口径分级归属中洗档`() {
        val form = BrushWasherHost.evaluate(12.0, 6.0, 14.0)
        assertEquals(WasherSizeTier.MEDIUM, form.sizeTier)
    }

    @Test
    fun `小口径归入小洗档`() {
        val form = BrushWasherHost.evaluate(6.0, 4.0, 8.0)
        assertEquals(WasherSizeTier.SMALL, form.sizeTier)
    }

    // 手算：量程判定为 `<MIN || >MAX`，下限 0.5 含边界；0.5/0.5/0.5 不越界、腹径等于口径不触发关系非法，落 OK；
    // 紧邻界外第一值 0.4 小于口径下限，归 OUT_OF_RANGE。
    @Test
    fun `口径恰为量程下限合法紧邻零点四越界`() {
        val floor = BrushWasherHost.evaluate(0.5, 0.5, 0.5)
        assertEquals(WasherErrorCode.OK, floor.errorCode)
        val outside = BrushWasherHost.evaluate(0.4, 0.5, 0.5)
        assertEquals(WasherErrorCode.OUT_OF_RANGE, outside.errorCode)
    }

    // 手算：上限 30/20/40 均不大于 MAX，含边界，落 OK；紧邻界外 30.1 超过口径上限，归 OUT_OF_RANGE。
    @Test
    fun `三径恰为量程上限合法紧邻三十点一越界`() {
        val ceil = BrushWasherHost.evaluate(30.0, 20.0, 40.0)
        assertEquals(WasherErrorCode.OK, ceil.errorCode)
        val outside = BrushWasherHost.evaluate(30.1, 20.0, 40.0)
        assertEquals(WasherErrorCode.OUT_OF_RANGE, outside.errorCode)
    }

    // 手算：分级 `mouth < 8` 小洗、`mouth > 16` 大洗，8 与 16 均不命中两侧，归中洗档。
    @Test
    fun `分级阈值八与十六归中洗档`() {
        assertEquals(WasherSizeTier.MEDIUM, BrushWasherHost.evaluate(8.0, 5.0, 10.0).sizeTier)
        assertEquals(WasherSizeTier.MEDIUM, BrushWasherHost.evaluate(16.0, 5.0, 18.0).sizeTier)
    }

    // 手算：关系判定为 `belly < mouth`，腹径等于口径不触发；坡度分子为零，rimSlope=0，落 OK。
    @Test
    fun `腹径等于口径合法坡度为零`() {
        val form = BrushWasherHost.evaluate(10.0, 6.0, 10.0)
        assertEquals(WasherErrorCode.OK, form.errorCode)
        assertEquals(0.0, form.rimSlope, 1e-9)
    }

    @Test
    fun `批量逐条判定互不影响`() {
        val inputs = listOf(
            Triple(10.0, 6.0, 12.0),
            Triple(0.0, 6.0, 12.0),
            Triple(Double.NaN, 4.0, 9.0)
        )
        val results = BrushWasherHost.evaluateAll(inputs)
        assertEquals(3, results.size)
        assertEquals(WasherErrorCode.OK, results[0].errorCode)
        assertTrue(results[1].errorCode != WasherErrorCode.OK)
        assertTrue(results[2].errorCode != WasherErrorCode.OK)
    }
}
