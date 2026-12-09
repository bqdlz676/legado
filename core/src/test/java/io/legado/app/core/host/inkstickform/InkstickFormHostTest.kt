package io.legado.app.core.host.inkstickform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨锭形制核算测试：覆盖正常折算、边界尺寸、非法入参、空态统计与幂等性。
 * 口径与 Host 注释一致：尺寸单位 cm，体积 cm³，烟料 g，出墨 ml。
 */
class InkstickFormHostTest {

    private val host = InkstickFormHost()
    private val stats = InkstickFormStats()

    @Test
    fun `正常尺寸折算出单锭体积`() {
        val result = host.calculate(10.0, 5.0, 2.0)
        assertTrue(result is FormResult.Ok)
        val ok = result as FormResult.Ok
        assertEquals(100.0, ok.data.volumeCm3, 1e-9)
    }

    @Test
    fun `正常尺寸折算出烟料用量`() {
        val ok = host.calculate(10.0, 5.0, 2.0) as FormResult.Ok
        // 锭重 100 × 0.92 = 92 g；烟料 92 × 0.32 = 29.44 g
        assertEquals(29.44, ok.data.sootMassGram, 1e-9)
    }

    @Test
    fun `正常尺寸折算出磨墨出墨量`() {
        val ok = host.calculate(10.0, 5.0, 2.0) as FormResult.Ok
        // 锭重 92 g × 0.18 ml/g = 16.56 ml
        assertEquals(16.56, ok.data.inkYieldMl, 1e-9)
    }

    @Test
    fun `锭长低于下限返回 BELOW_MIN`() {
        val fail = host.calculate(0.05, 5.0, 2.0) as FormResult.Fail
        assertEquals(FormErrorCode.BELOW_MIN, fail.code)
    }

    @Test
    fun `锭宽超过上限返回 ABOVE_MAX`() {
        val fail = host.calculate(10.0, 35.0, 2.0) as FormResult.Fail
        assertEquals(FormErrorCode.ABOVE_MAX, fail.code)
    }

    @Test
    fun `长度为 NaN 返回 NOT_FINITE 不抛异常`() {
        val fail = host.calculate(Double.NaN, 5.0, 2.0) as FormResult.Fail
        assertEquals(FormErrorCode.NOT_FINITE, fail.code)
    }

    @Test
    fun `宽度为零按下限兜底失败`() {
        val fail = host.calculate(10.0, 0.0, 2.0) as FormResult.Fail
        assertTrue(fail.code == FormErrorCode.BELOW_MIN)
    }

    @Test
    fun `尺寸为无穷大返回 NOT_FINITE`() {
        val fail = host.calculate(10.0, Double.POSITIVE_INFINITY, 2.0) as FormResult.Fail
        assertEquals(FormErrorCode.NOT_FINITE, fail.code)
    }

    @Test
    fun `负锭长返回越界错误而非异常`() {
        val fail = host.calculate(-3.0, 5.0, 2.0) as FormResult.Fail
        assertEquals(FormErrorCode.BELOW_MIN, fail.code)
    }

    @Test
    fun `同一输入两次核算结果一致幂等`() {
        val first = host.calculate(8.0, 4.0, 1.5)
        val second = host.calculate(8.0, 4.0, 1.5)
        assertEquals(first, second)
    }

    @Test
    fun `空批次统计返回零值摘要`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.totalVolumeCm3, 1e-9)
        assertEquals(0.0, summary.avgVolumeCm3, 1e-9)
        assertEquals(0.0, summary.maxVolumeCm3, 1e-9)
        assertEquals(0.0, summary.minVolumeCm3, 1e-9)
    }

    @Test
    fun `多锭合计体积逐笔累加`() {
        val a = host.calculate(10.0, 5.0, 2.0) as FormResult.Ok
        val b = host.calculate(6.0, 3.0, 1.0) as FormResult.Ok
        val summary = stats.summarize(listOf(a.data, b.data))
        assertEquals(2, summary.count)
        assertEquals(118.0, summary.totalVolumeCm3, 1e-9)
    }

    @Test
    fun `空表平均体积受除零保护返回零`() {
        assertEquals(0.0, stats.averageSootPerStick(emptyList()), 1e-9)
        assertEquals(0.0, stats.averageYieldPerStick(emptyList()), 1e-9)
    }

    @Test
    fun `成功结果字段均非 null`() {
        val ok = host.calculate(10.0, 5.0, 2.0) as FormResult.Ok
        assertNotNull(ok.data.volumeCm3)
        assertNotNull(ok.data.sootMassGram)
        assertNotNull(ok.data.inkYieldMl)
    }

    @Test
    fun `最小边界尺寸 0_1 通过校验`() {
        val result = host.calculate(0.1, 0.1, 0.1)
        assertTrue(result is FormResult.Ok)
    }

    @Test
    fun `最大边界尺寸 30_0 通过校验`() {
        val result = host.calculate(30.0, 30.0, 30.0)
        assertTrue(result is FormResult.Ok)
    }

    @Test
    fun `汇总封装结果时自动剔除失败锭`() {
        val ok = host.calculate(10.0, 5.0, 2.0)
        val bad = host.calculate(Double.NaN, 5.0, 2.0)
        val summary = stats.summarizeResults(listOf(ok, bad))
        assertEquals(1, summary.count)
    }

    @Test
    fun `出墨量为零的批次烟耗比返回零兜底`() {
        assertEquals(0.0, stats.sootPerYieldRatio(emptyList()), 1e-9)
    }
}
