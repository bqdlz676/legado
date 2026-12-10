package io.legado.app.core.host.zhushaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * zhushaform 单测：覆盖正常采样、边界（0/1/极大/NaN）、非法入参、幂等、空态与统计汇总。
 * 为什么断言错误码而不是断言不抛异常：本层契约是“坏数据走错误码”，必须把错误码钉死。
 */
class ZhushaformHostTest {

    private val host = ZhushaformHost()

    @Test
    fun `合法采样返回 OK 且携带指标`() {
        val result = host.analyze(InkRingSample(2.0, 0.8))
        assertEquals(RingIssue.OK, result.issue)
        assertNotNull(result.metrics)
    }

    @Test
    fun `锐度落在 0 到 1 区间`() {
        val metrics = host.analyze(InkRingSample(1.0, 0.9)).metrics!!
        assertTrue(metrics.sharpness in 0.0..1.0)
    }

    @Test
    fun `外晕半径不小于主环半径`() {
        val metrics = host.analyze(InkRingSample(2.5, 0.7)).metrics!!
        assertTrue(metrics.haloRadius >= 2.5)
    }

    @Test
    fun `中心浓度不超过采样不透明度`() {
        val metrics = host.analyze(InkRingSample(1.5, 0.6)).metrics!!
        assertTrue(metrics.centerDensity <= 0.6 + 1e-9)
    }

    @Test
    fun `负半径返回负半径错误码且指标为空`() {
        val result = host.analyze(InkRingSample(-1.0, 0.5))
        assertEquals(RingIssue.RADIUS_NEGATIVE, result.issue)
        assertNull(result.metrics)
    }

    @Test
    fun `NaN 半径返回 NaN 错误码`() {
        val result = host.analyze(InkRingSample(Double.NaN, 0.5))
        assertEquals(RingIssue.RADIUS_NAN, result.issue)
    }

    @Test
    fun `无穷半径返回无穷半径错误码`() {
        val result = host.analyze(InkRingSample(Double.POSITIVE_INFINITY, 0.5))
        assertEquals(RingIssue.RADIUS_INFINITE, result.issue)
    }

    @Test
    fun `不透明度大于 1 返回越界错误码`() {
        val result = host.analyze(InkRingSample(1.0, 1.2))
        assertEquals(RingIssue.OPACITY_OUT_OF_RANGE, result.issue)
    }

    @Test
    fun `不透明度小于 0 返回越界错误码`() {
        val result = host.analyze(InkRingSample(1.0, -0.2))
        assertEquals(RingIssue.OPACITY_OUT_OF_RANGE, result.issue)
    }

    @Test
    fun `NaN 不透明度返回 NaN 错误码`() {
        val result = host.analyze(InkRingSample(1.0, Double.NaN))
        assertEquals(RingIssue.OPACITY_NAN, result.issue)
    }

    @Test
    fun `无穷不透明度返回无穷错误码`() {
        val result = host.analyze(InkRingSample(1.0, Double.POSITIVE_INFINITY))
        assertEquals(RingIssue.OPACITY_INFINITE, result.issue)
    }

    @Test
    fun `半径为 0 时锐度等于不透明度`() {
        val metrics = host.analyze(InkRingSample(0.0, 0.8)).metrics!!
        assertEquals(0.8, metrics.sharpness, 1e-9)
    }

    @Test
    fun `极大半径下锐度趋近于 0`() {
        val metrics = host.analyze(InkRingSample(100.0, 1.0)).metrics!!
        assertTrue(metrics.sharpness < 1e-6)
    }

    @Test
    fun `同一输入重复分析结果一致即幂等`() {
        val sample = InkRingSample(2.0, 0.8)
        val first = host.analyze(sample)
        val second = host.analyze(sample)
        assertEquals(first.issue, second.issue)
        assertEquals(first.metrics?.sharpness ?: 0.0, second.metrics?.sharpness ?: 0.0, 1e-9)
    }

    @Test
    fun `空列表汇总得到确定空快照`() {
        val stats = FormStats.from(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.valid)
    }

    @Test
    fun `极浓采样中心浓度高于极淡采样`() {
        val thick = host.analyze(InkRingSample(1.0, 1.0)).metrics!!
        val faint = host.analyze(InkRingSample(1.0, 0.1)).metrics!!
        assertTrue(thick.centerDensity > faint.centerDensity)
    }

    @Test
    fun `校验器重复校验同一坏值错误码一致`() {
        val sample = InkRingSample(-3.0, 2.0)
        assertEquals(RingValidator.validate(sample).issue, RingValidator.validate(sample).issue)
    }

    @Test
    fun `批量结果中非法项计入 invalid 计数`() {
        val results = host.analyzeAll(listOf(
            InkRingSample(1.0, 0.5),
            InkRingSample(-1.0, 0.5),
            InkRingSample(1.0, Double.NaN)
        ))
        val stats = FormStats.from(results)
        assertEquals(3, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(2, stats.invalid)
    }
}
