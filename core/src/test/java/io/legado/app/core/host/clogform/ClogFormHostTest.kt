package io.legado.app.core.host.clogform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 屐板形制测试：覆盖正常折算、边界（0/1/极大/NaN）、非法入参、幂等与空态统计。
 * 断言期望值按 Model/Host 口径手算，不依赖运行时随机与时钟。
 */
class ClogFormHostTest {

    private val host = ClogFormHost()

    @Test
    fun `正常件踏面面积等于长乘宽`() {
        val result = host.evaluate(250.0, 90.0, 30.0)
        assertEquals(22500.0, result.treadArea, 1e-9)
        assertEquals(FormCode.OK, result.code)
    }

    @Test
    fun `接触面积按双齿齿厚齿宽折算`() {
        val result = host.evaluate(250.0, 90.0, 30.0)
        // 齿厚 250×0.08=20，齿宽 90×0.6=54，双齿 2×20×54=2160
        assertEquals(2160.0, result.contactArea, 1e-9)
    }

    @Test
    fun `需木料体积为板体加齿体`() {
        val result = host.evaluate(250.0, 90.0, 30.0)
        // 板体 22500×8=180000，齿体 2160×30=64800，合计 244800
        assertEquals(244800.0, result.volume, 1e-9)
    }

    @Test
    fun `合法回执带中文理由`() {
        val result = host.evaluate(200.0, 80.0, 20.0)
        assertEquals(FormCode.OK, result.code)
        assertTrue(result.reason.isNotBlank())
    }

    @Test
    fun `零宽低于下限判 below min`() {
        val result = host.evaluate(250.0, 0.0, 20.0)
        assertEquals(FormCode.BELOW_MIN, result.code)
        assertEquals(0.0, result.treadArea, 1e-9)
    }

    @Test
    fun `负屐长判 negative`() {
        val result = host.evaluate(-10.0, 80.0, 20.0)
        assertEquals(FormCode.NEGATIVE, result.code)
    }

    @Test
    fun `长含 NaN 判 non finite`() {
        val result = host.evaluate(Double.NaN, 80.0, 20.0)
        assertEquals(FormCode.NON_FINITE, result.code)
    }

    @Test
    fun `宽含正无穷判 non finite`() {
        val result = host.evaluate(200.0, Double.POSITIVE_INFINITY, 20.0)
        assertEquals(FormCode.NON_FINITE, result.code)
    }

    @Test
    fun `超长料判 above max`() {
        val result = host.evaluate(5000.0, 80.0, 20.0)
        assertEquals(FormCode.ABOVE_MAX, result.code)
    }

    @Test
    fun `边界一寸合法通过`() {
        val result = host.evaluate(1.0, 1.0, 0.0)
        assertEquals(FormCode.OK, result.code)
    }

    @Test
    fun `同输入两次折算结果一致幂等`() {
        val first = host.evaluate(180.0, 70.0, 15.0)
        val second = host.evaluate(180.0, 70.0, 15.0)
        assertEquals(first.treadArea, second.treadArea, 1e-9)
        assertEquals(first.contactArea, second.contactArea, 1e-9)
        assertEquals(first.volume, second.volume, 1e-9)
    }

    @Test
    fun `零齿高合法且只计板体`() {
        val result = host.evaluate(200.0, 80.0, 0.0)
        assertEquals(FormCode.OK, result.code)
        // 板体 16000×8=128000，齿体为零
        assertEquals(128000.0, result.volume, 1e-9)
    }

    @Test
    fun `接触面积恒非负`() {
        val result = host.evaluate(300.0, 100.0, 40.0)
        assertTrue(result.contactArea >= 0.0)
    }

    @Test
    fun `空统计快照归零且比率不除零`() {
        val stats = ClogFormStats.Empty
        assertEquals(0, stats.evaluations)
        assertEquals(0.0, stats.avgTreadArea, 1e-9)
        assertEquals(0.0, stats.okRatio, 1e-9)
        assertEquals(0.0, stats.invalidRatio, 1e-9)
    }

    @Test
    fun `记录仪合法件累加几何量非法件只挂回执`() {
        val recorder = ClogFormStats.Recorder()
        recorder.record(host.evaluate(200.0, 80.0, 20.0))
        recorder.record(host.evaluate(-5.0, 80.0, 20.0))
        val snapshot = recorder.snapshot()
        assertEquals(2, snapshot.evaluations)
        assertEquals(1, snapshot.okCount)
        assertEquals(1, snapshot.invalidCount)
        assertTrue(snapshot.treadAreaSum > 0.0)
    }
}
