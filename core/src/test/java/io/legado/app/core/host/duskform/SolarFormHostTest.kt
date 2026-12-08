package io.legado.app.core.host.duskform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形态分析单测：覆盖正常、边界、非法入参、幂等、空态与等值归属。
 */
class SolarFormHostTest {

    private val host = SolarFormHost()
    private val stats = SolarFormStats()

    private fun sample(minute: Int, altitude: Double) = SolarSample(minute, altitude)

    @Test
    fun `正常一日采样给出昼长与最大高度角时刻`() {
        val samples = listOf(
            sample(300, -2.0), sample(360, 0.5), sample(540, 12.0),
            sample(720, 20.0), sample(900, 8.0), sample(1080, 0.2), sample(1140, -3.0)
        )
        val r = host.analyze(samples)
        assertEquals(SolarFormCode.OK, r.errorCode)
        assertEquals(720, r.dayLengthMinutes)
        assertEquals(20.0, r.maxAltitude, 1e-9)
        assertEquals(720, r.maxMinute)
    }

    @Test
    fun `空采样返回 EMPTY 错误码且不抛异常`() {
        val r = host.analyze(emptyList())
        assertEquals(SolarFormCode.EMPTY, r.errorCode)
        assertEquals(0, r.dayLengthMinutes)
        assertTrue(r.maxMinute < 0)
    }

    @Test
    fun `单点采样昼长为零最大角即该点`() {
        val r = host.analyze(listOf(sample(600, 15.0)))
        assertEquals(SolarFormCode.OK, r.errorCode)
        assertEquals(0, r.dayLengthMinutes)
        assertEquals(15.0, r.maxAltitude, 1e-9)
        assertEquals(600, r.maxMinute)
    }

    @Test
    fun `全部 NaN 返回 ALL_NAN`() {
        val r = host.analyze(listOf(sample(300, Double.NaN), sample(600, Double.NaN)))
        assertEquals(SolarFormCode.ALL_NAN, r.errorCode)
    }

    @Test
    fun `分钟为负返回越界错误码`() {
        val r = host.analyze(listOf(sample(-1, 5.0)))
        assertEquals(SolarFormCode.MINUTE_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `分钟等于 1440 返回越界错误码`() {
        val r = host.analyze(listOf(sample(1440, 5.0)))
        assertEquals(SolarFormCode.MINUTE_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `重复分钟返回重复错误码`() {
        val r = host.analyze(listOf(sample(600, 5.0), sample(600, 7.0)))
        assertEquals(SolarFormCode.DUPLICATE_MINUTE, r.errorCode)
    }

    @Test
    fun `极昼全部高于地平线昼长取满 1440`() {
        val samples = listOf(sample(0, 3.0), sample(720, 10.0), sample(1439, 4.0))
        val r = host.analyze(samples)
        assertEquals(SolarFormCode.OK, r.errorCode)
        assertEquals(1440, r.dayLengthMinutes)
    }

    @Test
    fun `极夜全部低于蒙影阈值昼长为零分界记 -1`() {
        val samples = listOf(sample(300, -10.0), sample(720, -12.0), sample(1140, -9.0))
        val r = host.analyze(samples)
        assertEquals(SolarFormCode.OK, r.errorCode)
        assertEquals(0, r.dayLengthMinutes)
        assertEquals(-1, r.dawnBoundary)
        assertEquals(-1, r.duskBoundary)
    }

    @Test
    fun `最大高度角等值时取较早分钟`() {
        val samples = listOf(sample(500, 10.0), sample(700, 10.0))
        val r = host.analyze(samples)
        assertEquals(500, r.maxMinute)
    }

    @Test
    fun `高度角恰为 0 不计入昼段`() {
        val samples = listOf(sample(300, 0.0), sample(600, 5.0), sample(900, 0.0))
        val r = host.analyze(samples)
        assertEquals(0, r.dayLengthMinutes)
    }

    @Test
    fun `高度角恰为 -6 计入晨昏分界`() {
        val samples = listOf(sample(300, -6.0), sample(600, 8.0), sample(900, -6.0))
        val r = host.analyze(samples)
        assertEquals(300, r.dawnBoundary)
        assertEquals(900, r.duskBoundary)
    }

    @Test
    fun `重复分析结果幂等一致`() {
        val samples = listOf(sample(360, 1.0), sample(720, 18.0), sample(1080, 1.0))
        assertEquals(host.analyze(samples), host.analyze(samples))
    }

    @Test
    fun `混入 NaN 时只在有效样本上计算`() {
        val samples = listOf(sample(300, Double.NaN), sample(600, 9.0), sample(900, Double.NaN))
        val r = host.analyze(samples)
        assertEquals(1, r.validSampleCount)
        assertEquals(9.0, r.maxAltitude, 1e-9)
    }

    @Test
    fun `混入 Inf 时只在有效样本上计算`() {
        val samples = listOf(sample(300, Double.POSITIVE_INFINITY), sample(600, 9.0), sample(900, Double.NEGATIVE_INFINITY))
        val r = host.analyze(samples)
        assertEquals(SolarFormCode.OK, r.errorCode)
        assertEquals(1, r.validSampleCount)
        assertEquals(9.0, r.maxAltitude, 1e-9)
    }

    @Test
    fun `全部 Inf 返回 ALL_NAN 兜底不抛异常`() {
        val r = host.analyze(listOf(sample(300, Double.POSITIVE_INFINITY), sample(600, Double.NEGATIVE_INFINITY)))
        assertEquals(SolarFormCode.ALL_NAN, r.errorCode)
        assertTrue(r.maxMinute < 0)
    }

    @Test
    fun `极大高度角不崩溃`() {
        val r = host.analyze(listOf(sample(720, 90.0)))
        assertEquals(SolarFormCode.OK, r.errorCode)
    }

    @Test
    fun `统计均值极值与覆盖计数正确`() {
        val samples = listOf(sample(300, -2.0), sample(600, 10.0), sample(900, 4.0))
        val s = stats.summarize(samples)
        assertEquals(3, s.sampleCount)
        assertEquals(3, s.validCount)
        assertEquals(4.0, s.meanAltitude, 1e-9)
        assertEquals(-2.0, s.minAltitude, 1e-9)
        assertEquals(10.0, s.maxAltitude, 1e-9)
        assertEquals(2, s.aboveHorizonCount)
        assertEquals(600, s.spanMinutes)
    }

    @Test
    fun `统计空列表返回确定默认值`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.sampleCount)
        assertTrue(s.meanAltitude.isNaN())
    }

    // 对账 · 详细入口上升走势回查昼段起止与高于地平线样本数。
    @Test
    fun `detail rising trend reports day boundaries`() {
        val samples = listOf(sample(300, 1.0), sample(720, 8.0))
        val d = host.analyzeDetail(samples)
        assertEquals(SolarFormCode.OK, d.code)
        assertEquals(SolarTrend.RISING, d.trend)
        assertEquals(300, d.boundary.dayStart)
        assertEquals(720, d.boundary.dayEnd)
        assertEquals(2, d.aboveHorizonCount)
    }

    // 对账 · 统计中位数取中间值，高于地平线占比按有效样本均分。
    @Test
    fun `stats median and above ratio`() {
        val samples = listOf(sample(300, -2.0), sample(600, 10.0), sample(900, 4.0))
        val s = stats.summarize(samples)
        assertEquals(4.0, s.medianAltitude, 1e-9)
        assertEquals(2.0 / 3.0, s.aboveRatio, 1e-9)
    }
}
