package io.legado.app.core.host.jadepolishform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 坯料形制 Host 测试（JUnit4）。
 * 覆盖正常路径、边界（0/1/极大/NaN）、非法入参、幂等、空态汇总与等值归属。
 */
class JadepolishformHostTest {

    private val host = JadepolishformHost()
    private val stats = JadepolishformStats()
    private val delta = 1e-9

    @Test
    fun `正常玉牌测算成功且字段齐全`() {
        val input = JadepolishformInput(60.0, 40.0, 10.0, 6.0, "plaque")
        val r = host.evaluate(input)
        assertTrue(r.ok)
        assertEquals(JadepolishformError.OK, r.errorCode)
        assertTrue(r.initialVolumeMm3 > 0.0)
        assertTrue(r.finalVolumeMm3 > 0.0)
        assertTrue(r.removableVolumeMm3 > 0.0)
        assertTrue(r.workHours > 0.0)
        assertTrue(r.yieldRate in 0.0..1.0)
    }

    @Test
    fun `成器率等于玉牌保留系数`() {
        val input = JadepolishformInput(60.0, 40.0, 10.0, 6.0, "plaque")
        val r = host.evaluate(input)
        assertEquals(0.70, r.yieldRate, delta)
    }

    @Test
    fun `去料量等于初始体积减成器体积`() {
        val input = JadepolishformInput(50.0, 30.0, 8.0, 5.0, "disc")
        val r = host.evaluate(input)
        assertEquals(r.initialVolumeMm3 - r.finalVolumeMm3, r.removableVolumeMm3, delta)
    }

    @Test
    fun `硬度越高工时越长`() {
        val soft = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 1.0, "bead"))
        val hard = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 10.0, "bead"))
        assertTrue(hard.workHours > soft.workHours)
    }

    @Test
    fun `positiveInf length rejected as input nan with zero volume`() {
        val r = host.evaluate(JadepolishformInput(Double.POSITIVE_INFINITY, 30.0, 8.0, 6.0, "disc"))
        assertFalse(r.ok)
        assertEquals(JadepolishformError.INPUT_NAN, r.errorCode)
        assertEquals(0.0, r.initialVolumeMm3, delta)
        assertEquals(0.0, r.workHours, delta)
        assertTrue(r.initialVolumeMm3.isFinite())
        assertFalse(r.initialVolumeMm3.isNaN())
    }

    @Test
    fun `negativeInf thickness rejected does not leak NaN yield`() {
        val r = host.evaluate(JadepolishformInput(40.0, 30.0, Double.NEGATIVE_INFINITY, 6.0, "disc"))
        assertFalse(r.ok)
        assertEquals(JadepolishformError.INPUT_NAN, r.errorCode)
        assertEquals(0.0, r.yieldRate, delta)
        assertTrue(r.yieldRate.isFinite())
        assertFalse(r.yieldRate.isNaN())
    }

    @Test
    fun `长度为零返回缺料错误码`() {
        val r = host.evaluate(JadepolishformInput(0.0, 40.0, 10.0, 6.0, "disc"))
        assertTrue(!r.ok)
        assertEquals(JadepolishformError.DIM_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `宽度为零返回缺料错误码`() {
        val r = host.evaluate(JadepolishformInput(40.0, 0.0, 10.0, 6.0, "disc"))
        assertEquals(JadepolishformError.DIM_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `厚度为零返回缺料错误码`() {
        val r = host.evaluate(JadepolishformInput(40.0, 30.0, 0.0, 6.0, "disc"))
        assertEquals(JadepolishformError.DIM_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `负长度返回负尺寸错误码`() {
        val r = host.evaluate(JadepolishformInput(-10.0, 30.0, 8.0, 6.0, "disc"))
        assertTrue(!r.ok)
        assertEquals(JadepolishformError.DIM_NEGATIVE, r.errorCode)
    }

    @Test
    fun `硬度低于一返回硬度越界错误码`() {
        val r = host.evaluate(JadepolishformInput(40.0, 30.0, 8.0, 0.5, "disc"))
        assertEquals(JadepolishformError.HARDNESS_RANGE, r.errorCode)
    }

    @Test
    fun `硬度高于十返回硬度越界错误码`() {
        val r = host.evaluate(JadepolishformInput(40.0, 30.0, 8.0, 10.5, "disc"))
        assertEquals(JadepolishformError.HARDNESS_RANGE, r.errorCode)
    }

    @Test
    fun `硬度为 NaN 返回 NaN 错误码`() {
        val r = host.evaluate(JadepolishformInput(40.0, 30.0, 8.0, Double.NaN, "disc"))
        assertEquals(JadepolishformError.INPUT_NAN, r.errorCode)
    }

    @Test
    fun `尺寸为 NaN 返回 NaN 错误码`() {
        val r = host.evaluate(JadepolishformInput(Double.NaN, 30.0, 8.0, 6.0, "disc"))
        assertEquals(JadepolishformError.INPUT_NAN, r.errorCode)
    }

    @Test
    fun `未知器形返回器形错误码`() {
        val r = host.evaluate(JadepolishformInput(40.0, 30.0, 8.0, 6.0, "vase"))
        assertEquals(JadepolishformError.SHAPE_UNKNOWN, r.errorCode)
    }

    @Test
    fun `极大尺寸不抛异常且成器率仍在册`() {
        val r = host.evaluate(JadepolishformInput(10000.0, 10000.0, 10000.0, 6.0, "ring"))
        assertTrue(r.ok)
        assertEquals(0.55, r.yieldRate, delta)
    }

    @Test
    fun `同一入参两次测算结果幂等`() {
        val input = JadepolishformInput(42.0, 27.0, 9.0, 7.0, "pendant")
        val a = host.evaluate(input)
        val b = host.evaluate(input)
        assertEquals(a.yieldRate, b.yieldRate, delta)
        assertEquals(a.workHours, b.workHours, delta)
        assertEquals(a.removableVolumeMm3, b.removableVolumeMm3, delta)
    }

    @Test
    fun `空列表汇总返回全零确定对象`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.count)
        assertEquals(0, s.okCount)
        assertEquals(0.0, s.avgYieldRate, delta)
        assertEquals(0.0, s.avgWorkHours, delta)
    }

    @Test
    fun `汇总只统计成功件均值`() {
        val ok = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 5.0, "plaque"))
        val bad = host.evaluate(JadepolishformInput(0.0, 30.0, 8.0, 5.0, "plaque"))
        val s = stats.summarize(listOf(ok, bad))
        assertEquals(2, s.count)
        assertEquals(1, s.okCount)
        assertEquals(ok.yieldRate, s.avgYieldRate, delta)
    }

    @Test
    fun `成功件占比按成功数除以总数`() {
        val ok = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 5.0, "plaque"))
        val bad = host.evaluate(JadepolishformInput(-1.0, 30.0, 8.0, 5.0, "plaque"))
        assertEquals(0.5, stats.successRatio(listOf(ok, bad)), delta)
    }

    @Test
    fun `单件成器率中位数等于自身`() {
        val ok = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 5.0, "plaque"))
        assertEquals(ok.yieldRate, stats.medianYield(listOf(ok)), delta)
    }

    @Test
    fun `成器率极差等于最高减最低`() {
        val a = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 5.0, "plaque"))
        val b = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 5.0, "bead"))
        assertEquals(a.yieldRate - b.yieldRate, stats.yieldSpread(listOf(a, b)), delta)
    }

    @Test
    fun `平均去料量为成功件去料均值`() {
        val ok = host.evaluate(JadepolishformInput(50.0, 30.0, 8.0, 5.0, "disc"))
        assertEquals(ok.removableVolumeMm3, stats.averageRemovable(listOf(ok)), delta)
    }

    @Test
    fun `NaN 硬度去除速率记零`() {
        assertEquals(0.0, host.removalRate(Double.NaN), delta)
    }

    @Test
    fun `成器等级边界归高档`() {
        assertEquals("优", host.describeYield(0.65))
        assertEquals("良", host.describeYield(0.50))
    }

    @Test
    fun `宽厚比最短边非正回退一`() {
        assertEquals(1.0, host.aspectRatio(30.0, 0.0, 0.0), delta)
    }

    @Test
    fun `错误码分组计数定位兜底原因`() {
        val bad1 = host.evaluate(JadepolishformInput(0.0, 30.0, 8.0, 5.0, "disc"))
        val bad2 = host.evaluate(JadepolishformInput(40.0, 30.0, 8.0, 5.0, "vase"))
        val counts = stats.countByError(listOf(bad1, bad2))
        assertEquals(1, counts[JadepolishformError.DIM_NON_POSITIVE])
        assertEquals(1, counts[JadepolishformError.SHAPE_UNKNOWN])
    }

    @Test
    fun `hardness band boundaries`() {
        assertEquals("中等", host.describeHardness(3.5))
        assertEquals("偏硬", host.describeHardness(6.5))
    }

    @Test
    fun `volume grade boundaries`() {
        assertEquals("小料", host.describeVolume(5000.0))
        assertEquals("中料", host.describeVolume(50000.0))
    }

    @Test
    fun `low yield grade flat`() {
        assertEquals("平", host.describeYield(0.3))
    }

    @Test
    fun `unknown shape retention zero`() {
        assertEquals(0.0, host.retentionOf("vase"), delta)
    }

    @Test
    fun `removal rate decays below base`() {
        val rate = host.removalRate(6.0)
        assertTrue(rate > 0.0)
        assertTrue(rate < 120.0)
    }

    @Test
    fun `validate collects multiple issues`() {
        val issues = host.validate(JadepolishformInput(-1.0, 30.0, 8.0, 5.0, "vase"))
        assertEquals(2, issues.size)
    }
}
