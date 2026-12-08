package io.legado.app.core.host.wheelsetform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 轮制几何 Host 测试：正常、边界、非法入参、幂等、空态、等值归属逐项覆盖。
 * 断言只走纯数值比对，不依赖任何平台类型。
 */
class WheelsetFormHostTest {

    private fun successOf(input: WheelsetFormInput): WheelsetFormStats {
        val result = WheelsetFormHost.evaluate(input)
        assertTrue("应当成功", result is FormResult.Success)
        return (result as FormResult.Success).stats
    }

    private fun failureCodeOf(input: WheelsetFormInput): FormErrorCode {
        val result = WheelsetFormHost.evaluate(input)
        assertTrue("应当失败", result is FormResult.Failure)
        return (result as FormResult.Failure).check.code
    }

    private fun validSample(): WheelsetFormInput {
        return WheelsetFormInput(
            wheelDiameter = 0.84,
            wheelTrack = 1.435,
            axleLength = 2.0,
            axleLoad = 10.0
        )
    }

    @Test
    fun `正常输入返回成功且派生量有限`() {
        val stats = successOf(validSample())
        assertTrue(stats.isValid)
        assertTrue(stats.allFinite())
        assertTrue(stats.turningRadius > 0.0)
        assertTrue(stats.wheelPressure > 0.0)
        assertTrue(stats.stability > 0.0)
    }

    @Test
    fun `转弯半径按半对角线公式计算`() {
        val radius = WheelsetFormHost.turningRadius(wheelTrack = 1.435, axleLength = 2.0)
        val expected = Math.sqrt(0.7175 * 0.7175 + 1.0 * 1.0)
        assertEquals(expected, radius, 1e-9)
    }

    @Test
    fun `轮压按轴载两倍接地投影计算`() {
        val pressure = WheelsetFormHost.wheelPressure(
            axleLoad = 10.0,
            wheelDiameter = 0.84,
            wheelTrack = 1.435
        )
        val expected = 10.0 / (2.0 * 0.84 * 1.435)
        assertEquals(expected, pressure, 1e-9)
    }

    @Test
    fun `稳定性系数为轮距比轴长`() {
        val stability = WheelsetFormHost.stability(wheelTrack = 1.435, axleLength = 2.0)
        assertEquals(0.7175, stability, 1e-9)
    }

    @Test
    fun `轮径 NaN 判 E_NAN`() {
        val bad = validSample().copy(wheelDiameter = Double.NaN)
        assertEquals(FormErrorCode.E_NAN, failureCodeOf(bad))
    }

    @Test
    fun `轮距 NaN 判 E_NAN`() {
        val bad = validSample().copy(wheelTrack = Double.NaN)
        assertEquals(FormErrorCode.E_NAN, failureCodeOf(bad))
    }

    @Test
    fun `轴载无穷大判 E_INFINITE`() {
        val bad = validSample().copy(axleLoad = Double.POSITIVE_INFINITY)
        assertEquals(FormErrorCode.E_INFINITE, failureCodeOf(bad))
    }

    @Test
    fun `负轴长判 E_NEGATIVE`() {
        val bad = validSample().copy(axleLength = -1.5)
        assertEquals(FormErrorCode.E_NEGATIVE, failureCodeOf(bad))
    }

    @Test
    fun `零轮径判 E_ZERO`() {
        val bad = validSample().copy(wheelDiameter = 0.0)
        assertEquals(FormErrorCode.E_ZERO, failureCodeOf(bad))
    }

    @Test
    fun `轮距大于轴长判 E_TRACK_EXCEED`() {
        val bad = validSample().copy(wheelTrack = 3.0, axleLength = 2.0)
        assertEquals(FormErrorCode.E_TRACK_EXCEED, failureCodeOf(bad))
    }

    @Test
    fun `轮径超上限判 E_OUT_OF_RANGE`() {
        val bad = validSample().copy(wheelDiameter = 5.0)
        assertEquals(FormErrorCode.E_OUT_OF_RANGE, failureCodeOf(bad))
    }

    @Test
    fun `负轴载判 E_NEGATIVE`() {
        val bad = validSample().copy(axleLoad = -2.0)
        assertEquals(FormErrorCode.E_NEGATIVE, failureCodeOf(bad))
    }

    @Test
    fun `重复评估结果幂等一致`() {
        val first = WheelsetFormHost.evaluate(validSample())
        val second = WheelsetFormHost.evaluate(validSample())
        assertEquals(first::class, second::class)
        val a = (first as FormResult.Success).stats
        val b = (second as FormResult.Success).stats
        assertEquals(a.turningRadius, b.turningRadius, 1e-12)
        assertEquals(a.wheelPressure, b.wheelPressure, 1e-12)
        assertEquals(a.stability, b.stability, 1e-12)
    }

    @Test
    fun `失败分支返回确定对象不为空`() {
        val result = WheelsetFormHost.evaluate(validSample().copy(axleLength = -1.0))
        assertTrue(result is FormResult.Failure)
        val failure = result as FormResult.Failure
        assertTrue(failure.check.code != FormErrorCode.OK)
        assertTrue(failure.check.message.isNotEmpty())
    }

    @Test
    fun `轴载零值按下限允许通过`() {
        val zeroLoad = validSample().copy(axleLoad = 0.0)
        val stats = successOf(zeroLoad)
        assertEquals(0.0, stats.wheelPressure, 1e-9)
    }

    @Test
    fun `贴下限尺寸等值归属有效`() {
        val lower = WheelsetFormInput(
            wheelDiameter = FormBounds.DIAMETER_MIN,
            wheelTrack = FormBounds.TRACK_MIN,
            axleLength = FormBounds.AXLE_MIN,
            axleLoad = FormBounds.LOAD_MIN
        )
        assertTrue(WheelsetFormHost.evaluate(lower) is FormResult.Success)
    }

    @Test
    fun `投影面积非正时轮压回退零`() {
        val pressure = WheelsetFormHost.wheelPressure(axleLoad = 4.0, wheelDiameter = 0.0, wheelTrack = 1.0)
        assertEquals(0.0, pressure, 1e-9)
    }

    @Test
    fun `稳定性档位均衡对应中等系数`() {
        val stats = successOf(validSample())
        assertEquals("均衡", stats.stabilityBand())
    }

    @Test
    fun `合法输入字段问题清单为空`() {
        assertTrue(WheelsetFormHost.issues(validSample()).isEmpty())
    }

    @Test
    fun `越界字段进入问题清单`() {
        val bad = validSample().copy(wheelDiameter = 5.0)
        val issues = WheelsetFormHost.issues(bad)
        assertTrue(issues.any { it.code == FormErrorCode.E_OUT_OF_RANGE })
    }

    @Test
    fun `轮周长度非正回退零`() {
        assertEquals(0.0, WheelsetFormHost.wheelCircumference(0.0), 1e-9)
        assertEquals(0.0, WheelsetFormHost.wheelCircumference(Double.NaN), 1e-9)
    }

    @Test
    fun `单轮承重为轴载一半`() {
        assertEquals(5.0, WheelsetFormHost.loadPerWheel(10.0), 1e-9)
    }

    @Test
    fun `投影包络非正回退零`() {
        assertEquals(0.0, WheelsetFormHost.envelopeArea(0.0, 2.0), 1e-9)
    }

    @Test
    fun `稳定余量为系数减窄险阈值`() {
        val stats = successOf(validSample())
        assertEquals(0.7175 - 0.6, stats.stabilityMargin(), 1e-9)
    }

    @Test
    fun `合法输入综合可上车`() {
        assertTrue(WheelsetFormHost.isComposable(validSample()))
    }
}
