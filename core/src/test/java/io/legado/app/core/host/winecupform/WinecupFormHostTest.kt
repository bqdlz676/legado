package io.legado.app.core.host.winecupform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * winecupform 测试：覆盖正常估算、边界（0 / 1 / 极大 / NaN）、非法入参、幂等、
 * 空态与档位等值归属；每条用例对应一条主逻辑的可回源断言。
 */
class WinecupFormHostTest {

    private val host = WinecupFormHost()
    private val stats = WinecupFormStats()

    @Test
    fun `正常器型校验通过`() {
        val model = host.validate(12.0, 6.0, 9.0)
        assertTrue(model.isValid)
        assertEquals(WinecupFormErrorCode.OK, model.errorCode)
    }

    @Test
    fun `正常器型估算容积为正`() {
        val output = host.assess(12.0, 6.0, 9.0)
        assertTrue(output.volumeMl > 0.0)
        assertEquals(WinecupFormErrorCode.OK, output.errorCode)
    }

    @Test
    fun `注口流速为正且有确定值`() {
        val output = host.assess(12.0, 6.0, 9.0)
        assertNotNull(output)
        assertTrue(output.flowMlPerSec > 0.0)
    }

    @Test
    fun `倾倒角钳制在零度到八十五度之间`() {
        val output = host.assess(12.0, 6.0, 9.0)
        assertTrue(output.pouringAngleDeg >= 0.0)
        assertTrue(output.pouringAngleDeg <= 85.0)
    }

    @Test
    fun `零高度判为器高越界`() {
        val model = host.validate(0.0, 6.0, 9.0)
        assertEquals(WinecupFormErrorCode.INVALID_HEIGHT, model.errorCode)
    }

    @Test
    fun `零口径判为口径越界`() {
        val model = host.validate(12.0, 0.0, 9.0)
        assertEquals(WinecupFormErrorCode.INVALID_MOUTH, model.errorCode)
    }

    @Test
    fun `零腹径判为腹径越界`() {
        val model = host.validate(12.0, 6.0, 0.0)
        assertEquals(WinecupFormErrorCode.INVALID_BELLY, model.errorCode)
    }

    @Test
    fun `负腹径判为腹径越界`() {
        val model = host.validate(12.0, 6.0, -3.0)
        assertEquals(WinecupFormErrorCode.INVALID_BELLY, model.errorCode)
    }

    @Test
    fun `腹径小于口径判为器型不成立`() {
        val model = host.validate(12.0, 9.0, 6.0)
        assertEquals(WinecupFormErrorCode.BELLY_LT_MOUTH, model.errorCode)
    }

    @Test
    fun `高度为 NaN 判为非有限数`() {
        val model = host.validate(Double.NaN, 6.0, 9.0)
        assertEquals(WinecupFormErrorCode.NOT_FINITE, model.errorCode)
    }

    @Test
    fun `口径为无穷大判为非有限数`() {
        val model = host.validate(12.0, Double.POSITIVE_INFINITY, 9.0)
        assertEquals(WinecupFormErrorCode.NOT_FINITE, model.errorCode)
    }

    @Test
    fun `超上限高度判为器高越界`() {
        val model = host.validate(200.0, 6.0, 9.0)
        assertEquals(WinecupFormErrorCode.INVALID_HEIGHT, model.errorCode)
    }

    @Test
    fun `非法输入估算输出回落零值且不抛异常`() {
        val output = host.assess(-1.0, 0.0, -2.0)
        assertEquals(0.0, output.volumeMl, 1e-9)
        assertEquals(0.0, output.flowMlPerSec, 1e-9)
        assertEquals(0.0, output.pouringAngleDeg, 1e-9)
    }

    @Test
    fun `同一模型重复评估结果一致幂等`() {
        val model = host.validate(12.0, 6.0, 9.0)
        val first = host.evaluate(model)
        val second = host.evaluate(model)
        assertEquals(first.volumeMl, second.volumeMl, 1e-9)
        assertEquals(first.flowMlPerSec, second.flowMlPerSec, 1e-9)
        assertEquals(first.pouringAngleDeg, second.pouringAngleDeg, 1e-9)
    }

    @Test
    fun `档位边界值归属写死：一百毫升归常杯`() {
        assertEquals(WinecupFormSize.MEDIUM, stats.sizeOf(100.0))
    }

    @Test
    fun `档位边界值归属写死：五百毫升归大爵`() {
        assertEquals(WinecupFormSize.LARGE, stats.sizeOf(500.0))
    }

    @Test
    fun `档位边界值归属写死：一千毫升归巨樽`() {
        assertEquals(WinecupFormSize.HUGE, stats.sizeOf(1000.0))
    }

    @Test
    fun `九十九点九毫升以下归小盏`() {
        assertEquals(WinecupFormSize.SMALL, stats.sizeOf(99.9))
    }

    @Test
    fun `容积对照：大器大于小器`() {
        val big = host.assess(20.0, 10.0, 14.0)
        val small = host.assess(8.0, 4.0, 6.0)
        assertTrue(stats.compareByVolume(big, small) > 0)
        assertTrue(stats.compareByVolume(small, big) < 0)
    }

    @Test
    fun `空样本平均容积回落零`() {
        assertEquals(0.0, stats.averageVolume(emptyList()), 1e-9)
    }

    @Test
    fun `空样本最大容积回落零`() {
        assertEquals(0.0, stats.maxVolume(emptyList()), 1e-9)
    }

    @Test
    fun `流速为零时倒空时长回落零不除零`() {
        val summary = stats.summarize(
            WinecupFormOutput(120.0, 0.0, 10.0, WinecupFormShape.STRAIGHT_MOUTH, WinecupFormErrorCode.OK, "t")
        )
        assertEquals(0.0, summary.pourSeconds, 1e-9)
    }
}
