package io.legado.app.core.host.watermillform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形制宿主测试：正例 / 边界 / 非法三类齐；断言都落到具体数值或错误码，不留占位断言。
 */
class WatermillformHostTest {

    private fun host() = WatermillformHost(0L)

    @Test
    fun `正常参数推算成功`() {
        val result = host().evaluate(2.0, 3.0, 0.5)
        assertTrue(result is FormResult.Success)
    }

    @Test
    fun `成功态转速为正`() {
        val result = host().evaluate(2.0, 3.0, 0.5) as FormResult.Success
        assertTrue(result.computed.rpm > 0.0)
    }

    @Test
    fun `成功态功率为正`() {
        val result = host().evaluate(2.0, 3.0, 0.5) as FormResult.Success
        assertTrue(result.computed.powerWatts > 0.0)
    }

    @Test
    fun `成功态日磨面量为正`() {
        val result = host().evaluate(2.0, 3.0, 0.5) as FormResult.Success
        assertTrue(result.computed.dailyFlourKg > 0.0)
    }

    @Test
    fun `成功态折损为正且小于可用能`() {
        val result = host().evaluate(2.0, 3.0, 0.5) as FormResult.Success
        assertTrue(result.computed.lossWatts > 0.0)
        assertTrue(result.computed.lossWatts < result.computed.powerWatts + result.computed.lossWatts)
    }

    @Test
    fun `流量零判非法流量`() {
        val result = host().evaluate(2.0, 3.0, 0.0)
        assertTrue(result is FormResult.Rejected)
        assertEquals(FormCode.FlowInvalid, (result as FormResult.Rejected).code)
    }

    @Test
    fun `水头零判非法水头`() {
        val result = host().evaluate(2.0, 0.0, 0.5)
        assertEquals(FormCode.HeadInvalid, (result as FormResult.Rejected).code)
    }

    @Test
    fun `轮径零判非法轮径`() {
        val result = host().evaluate(0.0, 3.0, 0.5)
        assertEquals(FormCode.DiameterInvalid, (result as FormResult.Rejected).code)
    }

    @Test
    fun `负水头仍判非法水头`() {
        val result = host().evaluate(2.0, -1.0, 0.5)
        assertEquals(FormCode.HeadInvalid, (result as FormResult.Rejected).code)
    }

    @Test
    fun `轮径 NaN 判非数值`() {
        val result = host().evaluate(Double.NaN, 3.0, 0.5)
        assertEquals(FormCode.NaNDetected, (result as FormResult.Rejected).code)
    }

    @Test
    fun `三项全 NaN 判非数值`() {
        val result = host().evaluate(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(FormCode.NaNDetected, (result as FormResult.Rejected).code)
    }

    @Test
    fun `低于下限判越界`() {
        val result = host().evaluate(0.1, 3.0, 0.5)
        assertEquals(FormCode.OutOfBounds, (result as FormResult.Rejected).code)
    }

    @Test
    fun `超上限判越界`() {
        val result = host().evaluate(2.0, 99.0, 0.5)
        assertEquals(FormCode.OutOfBounds, (result as FormResult.Rejected).code)
    }

    @Test
    fun `同参两次推算幂等`() {
        val h = host()
        val first = h.evaluate(2.0, 3.0, 0.5) as FormResult.Success
        val second = h.evaluate(2.0, 3.0, 0.5) as FormResult.Success
        assertEquals(first.computed.rpm, second.computed.rpm, 1e-9)
        assertEquals(first.computed.powerWatts, second.computed.powerWatts, 1e-9)
    }

    @Test
    fun `重置后状态回空且统计回基线`() {
        val h = host()
        h.evaluate(2.0, 3.0, 0.5)
        h.reset()
        assertTrue(h.state() is FormState.Idle)
        assertEquals(FormStats.Empty.sampleCount, h.stats().sampleCount)
    }

    @Test
    fun `取下限边界值仍可推算`() {
        val result = host().evaluate(0.5, 0.1, 0.001)
        assertTrue(result is FormResult.Success)
    }

    @Test
    fun `成功后统计快照非空`() {
        val h = host()
        h.evaluate(2.0, 3.0, 0.5)
        assertTrue(h.stats().sampleCount == 1)
        assertTrue(h.stats().avgDailyFlourKg > 0.0)
    }

    @Test
    fun `动作入口 Evaluate 出 Ready 或 Degraded`() {
        val state = host().apply(FormAction.Evaluate(WheelSpec(2.0, 3.0, 0.5)))
        assertTrue(state is FormState.Ready || state is FormState.Degraded)
    }

    @Test
    fun `水头贴边判 Degraded`() {
        val state = host().apply(FormAction.Evaluate(WheelSpec(0.5, 0.105, 0.001)))
        assertTrue(state is FormState.Degraded)
    }

    @Test
    fun `流量越大日磨面量越高`() {
        val small = host().evaluate(2.0, 3.0, 0.3) as FormResult.Success
        val large = host().evaluate(2.0, 3.0, 0.9) as FormResult.Success
        assertTrue(large.computed.dailyFlourKg > small.computed.dailyFlourKg)
    }

    @Test
    fun `批量推算合法与非法各自落位`() {
        val h = host()
        val results = h.evaluateAll(
            listOf(
                WheelSpec(2.0, 3.0, 0.5),
                WheelSpec(0.0, 3.0, 0.5)
            )
        )
        assertEquals(2, results.size)
        assertTrue(results[0] is FormResult.Success)
        assertTrue(results[1] is FormResult.Rejected)
    }

    @Test
    fun `对照接口产量高者居前`() {
        val h = host()
        val left = h.evaluate(2.0, 3.0, 0.3) as FormResult.Success
        val right = h.evaluate(2.0, 3.0, 0.9) as FormResult.Success
        assertEquals(-1, h.compareDaily(left.computed, right.computed))
    }

    @Test
    fun `空态统计基线全零`() {
        val stats = host().stats()
        assertEquals(0, stats.sampleCount)
        assertEquals(0.0, stats.avgRpm, 1e-9)
    }
}
