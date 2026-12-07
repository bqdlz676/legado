package io.legado.app.core.host.wellcurbform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 井具折算宿主测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等与空态。
 * 断言只走 org.junit.Assert；不依赖系统钟与 IO。
 */
class WellcurbformHostTest {

    private fun readyOf(state: WellcurbformState): WellcurbformResult {
        assertTrue("应为 Ready", state is WellcurbformState.Ready)
        return (state as WellcurbformState.Ready).result
    }

    private fun failedCodeOf(state: WellcurbformState): WellcurbformCode {
        assertTrue("应为 Failed", state is WellcurbformState.Failed)
        return (state as WellcurbformState.Failed).code
    }

    @Test
    fun `正常井具折算出 Ready 且归因码 Ok`() {
        val state = WellcurbformHost.dispatch(1.0, 10.0, 20.0, 12.0)
        val result = readyOf(state)
        assertEquals(WellcurbformCode.Ok, (state as WellcurbformState.Ready).code)
        assertTrue(result.wellVolumeL > 0.0)
        assertTrue(result.singleDrawL > 0.0)
    }

    @Test
    fun `桶容小于井容积时单次提水等于桶容`() {
        val result = readyOf(WellcurbformHost.dispatch(1.0, 10.0, 20.0, 12.0))
        assertEquals(20.0, result.singleDrawL, 1e-9)
    }

    @Test
    fun `桶容超过井容积时单次提水封顶到井容积`() {
        val result = readyOf(WellcurbformHost.dispatch(1.0, 10.0, 100000.0, 12.0))
        assertEquals(result.wellVolumeL, result.singleDrawL, 1e-9)
        assertTrue(result.singleDrawL < 100000.0)
    }

    @Test
    fun `绳索余量等于绳长减井深`() {
        val result = readyOf(WellcurbformHost.dispatch(1.0, 10.0, 20.0, 13.5))
        assertEquals(3.5, result.ropeMarginM, 1e-9)
    }

    @Test
    fun `日可提次受时间窗封顶`() {
        // 1 分钟作业窗、单吊 20 秒：时间路只够 3 吊，水量路充足
        val spec = WellcurbformSpec(1.0, 10.0, 20.0, 12.0, workWindowMin = 1.0, secondsPerDraw = 20.0)
        val result = readyOf(WellcurbformHost.dispatch(spec))
        assertEquals(3, result.dailyDrawCount)
    }

    @Test
    fun `日可提次受水量封顶`() {
        // 作业窗拉到极大、单吊 1 秒：时间路不封顶，次数由井容积/单次体积决定
        val spec = WellcurbformSpec(1.0, 10.0, 20.0, 12.0, workWindowMin = 100000.0, secondsPerDraw = 1.0)
        val result = readyOf(WellcurbformHost.dispatch(spec))
        assertTrue(result.dailyDrawCount > 0)
        assertTrue(result.dailyDrawCount <= (result.wellVolumeL / result.singleDrawL).toInt() + 1)
    }

    @Test
    fun `井径为零归 DiameterInvalid`() {
        val code = failedCodeOf(WellcurbformHost.dispatch(0.0, 10.0, 20.0, 12.0))
        assertEquals(WellcurbformCode.DiameterInvalid, code)
    }

    @Test
    fun `井深为负归 DepthInvalid`() {
        val code = failedCodeOf(WellcurbformHost.dispatch(1.0, -3.0, 20.0, 12.0))
        assertEquals(WellcurbformCode.DepthInvalid, code)
    }

    @Test
    fun `桶容为负归 CapacityInvalid`() {
        val code = failedCodeOf(WellcurbformHost.dispatch(1.0, 10.0, -5.0, 12.0))
        assertEquals(WellcurbformCode.CapacityInvalid, code)
    }

    @Test
    fun `绳长不足井深归 RopeShort`() {
        val code = failedCodeOf(WellcurbformHost.dispatch(1.0, 10.0, 20.0, 6.0))
        assertEquals(WellcurbformCode.RopeShort, code)
    }

    @Test
    fun `入参含 NaN 归 NaNInput`() {
        val state = WellcurbformHost.dispatch(Double.NaN, 10.0, 20.0, 12.0)
        assertEquals(WellcurbformCode.NaNInput, failedCodeOf(state))
    }

    @Test
    fun `入参含无穷归 NaNInput`() {
        val state = WellcurbformHost.dispatch(1.0, Double.POSITIVE_INFINITY, 20.0, 12.0)
        assertEquals(WellcurbformCode.NaNInput, failedCodeOf(state))
    }

    @Test
    fun `作业窗为零归 TimeInvalid`() {
        val spec = WellcurbformSpec(1.0, 10.0, 20.0, 12.0, workWindowMin = 0.0, secondsPerDraw = 20.0)
        assertEquals(WellcurbformCode.TimeInvalid, failedCodeOf(WellcurbformHost.dispatch(spec)))
    }

    @Test
    fun `同参两次折算结果一致幂等`() {
        val first = readyOf(WellcurbformHost.dispatch(1.0, 10.0, 20.0, 12.0))
        val second = readyOf(WellcurbformHost.dispatch(1.0, 10.0, 20.0, 12.0))
        assertEquals(first, second)
    }

    @Test
    fun `极小正值井径井深仍可折算`() {
        val result = readyOf(WellcurbformHost.dispatch(1e-6, 1e-6, 1e-6, 1e-6))
        assertTrue(result.wellVolumeL >= 0.0)
        assertTrue(result.singleDrawL > 0.0)
    }

    @Test
    fun `填充率为正且可回显入参`() {
        val result = readyOf(WellcurbformHost.dispatch(1.0, 10.0, 20.0, 12.0))
        assertTrue(result.fillRatio > 0.0)
        assertEquals(1.0, result.diameterM, 1e-9)
        assertEquals(10.0, result.depthM, 1e-9)
    }

    @Test
    fun `统计件空档与快照一致`() {
        val stats = WellcurbformStats.Empty
        assertEquals(0, stats.dispatched)
        assertEquals(stats, stats.snapshot())
    }
}
