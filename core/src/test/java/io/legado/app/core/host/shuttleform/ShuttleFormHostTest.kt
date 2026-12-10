package io.legado.app.core.host.shuttleform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梭身形制宿主测试：覆盖正例、边界（0/1/极大/NaN）、非法入参、幂等、空态与统计计数。
 * 断言给具体值或确定类型，不写占位断言。
 */
class ShuttleFormHostTest {

    private val host = ShuttleFormHost()
    private val nowMs = 1_700_000_000_000L

    @Test
    fun `正常规格膛容积为正且直膛长度扣去锥区`() {
        val state = host.analyze(120.0, 22.0, 10.0, nowMs)
        assertTrue(state is ShuttleFormState.Ready)
        val ready = state as ShuttleFormState.Ready
        assertTrue(ready.result.cavityVolumeMm3 > 0.0)
        // 直膛长 = 120 × (1 - 2×0.12) = 91.2mm，与锥区扣减口径逐值对照。
        assertEquals(91.2, ready.result.cavityLengthMm, 1e-9)
    }

    @Test
    fun `正常规格容纬纱长度为正并换算成米`() {
        val state = host.analyze(120.0, 22.0, 10.0, nowMs)
        val result = (state as ShuttleFormState.Ready).result
        assertTrue(result.yarnLengthMm > 0.0)
        assertEquals(result.yarnLengthMm / 1000.0, result.yarnLengthM, 1e-9)
    }

    @Test
    fun `膛径越细则单端锥度越大`() {
        val thin = (host.analyze(120.0, 22.0, 6.0, nowMs) as ShuttleFormState.Ready).result
        val thick = (host.analyze(120.0, 22.0, 10.0, nowMs) as ShuttleFormState.Ready).result
        assertTrue(thin.taperPerEnd > thick.taperPerEnd)
    }

    @Test
    fun `梭宽等于膛径时单端锥度为零`() {
        val state = host.analyze(120.0, 12.0, 12.0, nowMs)
        val result = (state as ShuttleFormState.Ready).result
        assertEquals(0.0, result.taperPerEnd, 1e-9)
        assertEquals(0.0, result.taperTwoEnd, 1e-9)
    }

    @Test
    fun `负梭长返回长度错误码不抛异常`() {
        val state = host.analyze(-30.0, 22.0, 10.0, nowMs)
        assertTrue(state is ShuttleFormState.Failed)
        assertEquals(FormErrorCode.ERR_LENGTH, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `零梭宽返回宽度错误码`() {
        val state = host.analyze(120.0, 0.0, 10.0, nowMs)
        assertEquals(FormErrorCode.ERR_WIDTH, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `膛径大于梭宽返回越界错误码`() {
        val state = host.analyze(120.0, 14.0, 18.0, nowMs)
        assertEquals(FormErrorCode.ERR_BORE_EXCEEDS_WIDTH, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `入参含 NaN 返回非有限错误码`() {
        val state = host.analyze(Double.NaN, 22.0, 10.0, nowMs)
        assertEquals(FormErrorCode.ERR_NAN, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `梭长超上限返回长度错误码`() {
        val state = host.analyze(300.0, 22.0, 10.0, nowMs)
        assertEquals(FormErrorCode.ERR_LENGTH, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `梭宽低于下限返回宽度错误码`() {
        val state = host.analyze(120.0, 5.0, 3.0, nowMs)
        assertEquals(FormErrorCode.ERR_WIDTH, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `零膛径返回膛径错误码且不触发除零`() {
        val state = host.analyze(120.0, 22.0, 0.0, nowMs)
        assertEquals(FormErrorCode.ERR_BORE, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `纱径为零返回纱线错误码`() {
        val spec = ShuttleFormSpec(120.0, 22.0, 10.0, 0.0)
        val state = host.analyze(spec, nowMs)
        assertEquals(FormErrorCode.ERR_YARN, (state as ShuttleFormState.Failed).code)
    }

    @Test
    fun `最小合法膛径贴近下限降为 Degraded 不判失败`() {
        val state = host.analyze(120.0, 16.0, 3.0, nowMs)
        assertTrue(state is ShuttleFormState.Degraded)
    }

    @Test
    fun `最大合法尺寸走 Ready`() {
        val state = host.analyze(220.0, 40.0, 22.0, nowMs)
        assertTrue(state is ShuttleFormState.Ready)
    }

    @Test
    fun `同一入参重复分析结果幂等一致`() {
        val first = host.analyze(120.0, 22.0, 10.0, nowMs)
        val second = host.analyze(120.0, 22.0, 10.0, nowMs)
        assertEquals(first, second)
    }

    @Test
    fun `统计空态基线全零`() {
        val fresh = ShuttleFormHost()
        val stats = fresh.snapshot()
        assertEquals(0, stats.callCount)
        assertEquals(0, stats.readyCount)
        assertEquals(0, stats.failedCount)
        assertEquals(0, stats.degradedCount)
    }

    @Test
    fun `失败调用计入 failedCount`() {
        host.analyze(-1.0, 22.0, 10.0, nowMs)
        val stats = host.snapshot()
        assertEquals(1, stats.failedCount)
        assertEquals(1, stats.callCount)
    }

    @Test
    fun `复位后状态回到 Empty 且计数清空`() {
        host.analyze(120.0, 22.0, 10.0, nowMs)
        host.reset(nowMs + 1L)
        assertTrue(host.lastState is ShuttleFormState.Empty)
        assertEquals(0, host.snapshot().callCount)
    }
}
