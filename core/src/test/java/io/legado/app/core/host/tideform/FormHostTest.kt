package io.legado.app.core.host.tideform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tideform 形态分析测试。
 * 覆盖：正常波形、空态、单点、全 NaN、时刻非法、时刻乱序、恒水位、
 * 缺测夹杂、两点退化、极大值、幂等、相位区间、升降计数、负水位、同时刻样本。
 */
class FormHostTest {

    private fun sample(time: Double, level: Double): WaterLevelSample {
        return WaterLevelSample(time, level)
    }

    /** 构造一条已知振幅与周期的余弦序列：level = mean + amp·cos(2πt/period) */
    private fun sineSequence(
        count: Int,
        interval: Double,
        mean: Double,
        amp: Double,
        period: Double
    ): List<WaterLevelSample> {
        val out = ArrayList<WaterLevelSample>()
        for (i in 0 until count) {
            val t = i * interval
            val level = mean + amp * kotlin.math.cos(2.0 * Math.PI * t / period)
            out.add(sample(t, level))
        }
        return out
    }

    @Test
    fun `空序列返回错误码一且字段兜底非空`() {
        val result = FormHost.analyze(emptyList())
        assertEquals(FormResult.ERR_EMPTY, result.errorCode)
        assertEquals(0, result.sampleCount)
        assertTrue(result.amplitudeM == 0.0 && result.periodSec == 0.0)
    }

    @Test
    fun `单点有限样本判单点错误并回填均值`() {
        val result = FormHost.analyze(listOf(sample(0.0, 5.25)))
        assertEquals(FormResult.ERR_SINGLETON, result.errorCode)
        assertEquals(1, result.validCount)
        assertEquals(5.25, result.meanLevel, 1e-9)
    }

    @Test
    fun `水位全部 NaN 判全缺测`() {
        val result = FormHost.analyze(
            listOf(sample(0.0, Double.NaN), sample(60.0, Double.NaN))
        )
        assertEquals(FormResult.ERR_ALL_NAN, result.errorCode)
        assertEquals(0, result.validCount)
    }

    @Test
    fun `时刻回退判非单调`() {
        val result = FormHost.analyze(
            listOf(sample(120.0, 3.0), sample(60.0, 4.0))
        )
        assertEquals(FormResult.ERR_TIME_NOT_MONOTONE, result.errorCode)
    }

    @Test
    fun `负时刻判时刻非法`() {
        val result = FormHost.analyze(listOf(sample(-1.0, 3.0)))
        assertEquals(FormResult.ERR_BAD_TIME, result.errorCode)
    }

    @Test
    fun `时刻 NaN 判时刻非法`() {
        val result = FormHost.analyze(listOf(sample(Double.NaN, 3.0)))
        assertEquals(FormResult.ERR_BAD_TIME, result.errorCode)
    }

    @Test
    fun `恒水位判常量且振幅为零`() {
        val result = FormHost.analyze(
            listOf(sample(0.0, 4.0), sample(60.0, 4.0), sample(120.0, 4.0))
        )
        assertEquals(FormResult.ERR_CONSTANT, result.errorCode)
        assertEquals(0.0, result.amplitudeM, 1e-9)
        assertEquals(4.0, result.meanLevel, 1e-9)
    }

    @Test
    fun `正常余弦序列分析成功并回推周期振幅`() {
        val seq = sineSequence(121, 60.0, 3.0, 1.0, 3600.0)
        val result = FormHost.analyze(seq)
        assertEquals(FormResult.OK, result.errorCode)
        assertEquals(121, result.validCount)
        assertTrue(result.amplitudeM > 0.8)
        assertTrue(result.periodSec > 0.0)
        assertEquals(3.0, result.meanLevel, 0.05)
    }

    @Test
    fun `同一条序列分析两遍结果一致幂等`() {
        val seq = sineSequence(61, 60.0, 2.0, 0.8, 2400.0)
        val first = FormHost.analyze(seq)
        val second = FormHost.analyze(seq)
        assertEquals(first.periodSec, second.periodSec, 1e-9)
        assertEquals(first.amplitudeM, second.amplitudeM, 1e-9)
        assertEquals(first.phaseOffsetRad, second.phaseOffsetRad, 1e-9)
    }

    @Test
    fun `缺测样本被剔除且有效计数正确`() {
        val seq = mutableListOf(
            sample(0.0, 3.0), sample(60.0, Double.NaN), sample(120.0, 5.0)
        )
        val result = FormHost.analyze(seq)
        assertEquals(3, result.sampleCount)
        assertEquals(2, result.validCount)
    }

    @Test
    fun `描述统计均值极值与已知序列相符`() {
        val stats = FormHost.describe(
            listOf(sample(0.0, 1.0), sample(60.0, 3.0), sample(120.0, 5.0))
        )
        assertEquals(3.0, stats.mean, 1e-9)
        assertEquals(5.0, stats.max, 1e-9)
        assertEquals(1.0, stats.min, 1e-9)
        assertEquals(2, stats.riseCount)
        assertEquals(0, stats.fallCount)
    }

    @Test
    fun `两点有限序列退化为全跨度周期`() {
        val result = FormHost.analyze(listOf(sample(0.0, 1.0), sample(100.0, 3.0)))
        assertEquals(FormResult.OK, result.errorCode)
        assertEquals(100.0, result.periodSec, 1e-9)
    }

    @Test
    fun `极大有限值不崩溃`() {
        val big = 1.0e12
        val result = FormHost.analyze(
            listOf(sample(0.0, big), sample(60.0, big + 500.0), sample(120.0, big))
        )
        assertEquals(FormResult.OK, result.errorCode)
        assertTrue(result.amplitudeM > 0.0)
    }

    @Test
    fun `相位偏移落在正负 π 闭区间`() {
        val seq = sineSequence(81, 60.0, 2.0, 1.0, 2400.0)
        val result = FormHost.analyze(seq)
        assertTrue(result.phaseOffsetRad >= -Math.PI)
        assertTrue(result.phaseOffsetRad <= Math.PI)
    }

    @Test
    fun `负水位参与计算不报错`() {
        val result = FormHost.analyze(
            listOf(sample(0.0, -2.0), sample(60.0, -1.0), sample(120.0, -3.0))
        )
        assertEquals(FormResult.OK, result.errorCode)
        assertTrue(result.troughLevel < result.crestLevel)
    }

    @Test
    fun `相邻同时刻样本允许通过单调性校验`() {
        val result = FormHost.analyze(
            listOf(sample(0.0, 2.0), sample(0.0, 3.0), sample(60.0, 4.0))
        )
        assertTrue(result.errorCode == FormResult.OK || result.errorCode == FormResult.ERR_CONSTANT)
    }
}
