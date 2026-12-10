package io.legado.app.core.host.cometform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cometform 宿主测试。
 * 覆盖：正常拟合、单点/空态、边界（0/1/重合时刻）、非法入参（NaN/越界/乱序）、幂等、统计快照。
 */
class CometFormHostTest {

    private val host = CometFormHost()
    private val stats = CometFormStatsCalculator()

    private fun sample(t: Double, az: Double, alt: Double, bright: Double) =
        CometObservation(t = t, azimuthDeg = az, altitudeDeg = alt, brightness = bright)

    @Test
    fun `空采样返回错误码 EMPTY 且不抛异常`() {
        val state = host.analyze(emptyList(), 0.0)
        assertTrue(state is CometFormState.Ready)
        val ready = state as CometFormState.Ready
        assertEquals(CometFormErrors.EMPTY, ready.errorCode)
        assertEquals(0.0, ready.visibleDuration, 1.0e-9)
        assertNull(ready.fit)
    }

    @Test
    fun `单点返回 SINGLE_POINT 且拟合为空时长记零`() {
        val state = host.analyze(listOf(sample(1.0, 30.0, 10.0, 0.6)), 0.0)
        val ready = state as CometFormState.Ready
        assertEquals(CometFormErrors.SINGLE_POINT, ready.errorCode)
        assertNull(ready.fit)
        assertEquals(0.0, ready.visibleDuration, 1.0e-9)
        assertEquals(0.6, ready.peakBrightness, 1.0e-9)
    }

    @Test
    fun `两点直线拟合斜率与截距正确`() {
        val samples = listOf(
            sample(0.0, 10.0, 20.0, 0.5),
            sample(10.0, 30.0, 40.0, 0.8)
        )
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.OK, ready.errorCode)
        val fit = requireNotNull(ready.fit) { "就绪态应有拟合结果" }
        assertEquals(2.0, fit.slopeAzimuth, 1.0e-9)
        assertEquals(10.0, fit.interceptAzimuth, 1.0e-9)
        assertEquals(2.0, fit.slopeAltitude, 1.0e-9)
        assertEquals(20.0, fit.interceptAltitude, 1.0e-9)
    }

    @Test
    fun `完美直线残差均方根接近零`() {
        val samples = listOf(
            sample(0.0, 0.0, 0.0, 0.3),
            sample(5.0, 10.0, 5.0, 0.5),
            sample(10.0, 20.0, 10.0, 0.7)
        )
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        val fit = requireNotNull(ready.fit) { "就绪态应有拟合结果" }
        assertTrue(fit.rmsResidual < 1.0e-9)
    }

    @Test
    fun `峰值亮度与峰值时刻被正确选取`() {
        val samples = listOf(
            sample(0.0, 0.0, 0.0, 0.4),
            sample(4.0, 10.0, 5.0, 0.9),
            sample(8.0, 20.0, 10.0, 0.6)
        )
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(0.9, ready.peakBrightness, 1.0e-9)
        assertEquals(4.0, ready.peakTime, 1.0e-9)
    }

    @Test
    fun `可见时长取高于下限首末采样之差`() {
        val samples = listOf(
            sample(0.0, 0.0, 0.0, 0.2),
            sample(3.0, 10.0, 5.0, 0.7),
            sample(7.0, 20.0, 10.0, 0.8)
        )
        val ready = host.analyze(samples, 0.5) as CometFormState.Ready
        assertEquals(4.0, ready.visibleDuration, 1.0e-9)
    }

    @Test
    fun `全部低于下限时可见时长记零`() {
        val samples = listOf(
            sample(0.0, 0.0, 0.0, 0.1),
            sample(6.0, 20.0, 10.0, 0.2)
        )
        val ready = host.analyze(samples, 0.5) as CometFormState.Ready
        assertEquals(0.0, ready.visibleDuration, 1.0e-9)
    }

    @Test
    fun `亮度 NaN 返回 NON_FINITE 错误码`() {
        val samples = listOf(sample(0.0, 0.0, 0.0, Double.NaN), sample(2.0, 10.0, 5.0, 0.5))
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.NON_FINITE, ready.errorCode)
    }

    @Test
    fun `时刻无穷返回 NON_FINITE 错误码`() {
        val samples = listOf(sample(Double.POSITIVE_INFINITY, 0.0, 0.0, 0.5), sample(2.0, 10.0, 5.0, 0.5))
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.NON_FINITE, ready.errorCode)
    }

    @Test
    fun `方位角越界返回 ANGLE_OUT_OF_RANGE`() {
        val samples = listOf(sample(0.0, 400.0, 0.0, 0.5), sample(2.0, 10.0, 5.0, 0.5))
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.ANGLE_OUT_OF_RANGE, ready.errorCode)
    }

    @Test
    fun `高度角越界返回 ANGLE_OUT_OF_RANGE`() {
        val samples = listOf(sample(0.0, 10.0, 100.0, 0.5), sample(2.0, 10.0, 5.0, 0.5))
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.ANGLE_OUT_OF_RANGE, ready.errorCode)
    }

    @Test
    fun `时刻乱序返回 NON_MONOTONIC_TIME`() {
        val samples = listOf(sample(5.0, 10.0, 5.0, 0.5), sample(2.0, 20.0, 10.0, 0.6))
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.NON_MONOTONIC_TIME, ready.errorCode)
    }

    @Test
    fun `重合时刻两点拟合退化为 null 且不崩溃`() {
        val samples = listOf(sample(3.0, 10.0, 5.0, 0.5), sample(3.0, 20.0, 10.0, 0.6))
        val ready = host.analyze(samples, 0.0) as CometFormState.Ready
        assertEquals(CometFormErrors.OK, ready.errorCode)
        assertNull(ready.fit)
    }

    @Test
    fun `重复分析结果幂等`() {
        val samples = listOf(sample(0.0, 0.0, 0.0, 0.4), sample(9.0, 18.0, 9.0, 0.8))
        val first = host.analyze(samples, 0.3) as CometFormState.Ready
        val second = host.analyze(samples, 0.3) as CometFormState.Ready
        assertEquals(first.errorCode, second.errorCode)
        assertEquals(first.peakBrightness, second.peakBrightness, 1.0e-9)
        assertEquals(first.visibleDuration, second.visibleDuration, 1.0e-9)
    }

    @Test
    fun `统计快照给出均值与峰值均值比`() {
        val samples = listOf(sample(0.0, 0.0, 0.0, 0.5), sample(10.0, 20.0, 10.0, 0.9))
        val state = host.analyze(samples, 0.0)
        val snapshot = stats.summarize(state, 0.0)
        assertEquals(2, snapshot.sampleCount)
        assertEquals(0.7, snapshot.meanBrightness, 1.0e-9)
        assertEquals(0.9 / 0.7, snapshot.peakToMeanRatio, 1.0e-9)
    }

    @Test
    fun `最长连续可见段按上下限扫描`() {
        val samples = listOf(
            sample(0.0, 0.0, 0.0, 0.2),
            sample(2.0, 10.0, 5.0, 0.7),
            sample(4.0, 20.0, 10.0, 0.8),
            sample(6.0, 30.0, 15.0, 0.2)
        )
        val snapshot = stats.summarize(host.analyze(samples, 0.5), 0.5)
        assertEquals(2.0, snapshot.longestRunSec, 1.0e-9)
    }

    @Test
    fun `空态统计常量字段归零`() {
        assertEquals(0, CometFormStats.Empty.sampleCount)
        assertEquals("无观测", CometFormStats.Empty.qualityTag)
        assertFalse(CometFormStats.Empty.fitAvailable)
    }

    @Test
    fun `汇总兜底态不被非有限亮度污染`() {
        val samples = listOf(sample(0.0, 0.0, 0.0, Double.NaN), sample(2.0, 10.0, 5.0, 0.5))
        val state = host.analyze(samples, 0.0)
        val snapshot = stats.summarize(state, 0.0)
        assertFalse(snapshot.meanBrightness.isNaN())
        assertFalse(snapshot.meanBrightness.isInfinite())
        assertEquals(1, snapshot.sampleCount)
        assertEquals(0.5, snapshot.meanBrightness, 1.0e-9)
    }
}
