package io.legado.app.core.host.skeletonpulse

import io.legado.app.core.host.skeletonpulse.PulseEvent
import io.legado.app.core.host.skeletonpulse.PulseHostState
import io.legado.app.core.host.skeletonpulse.PulseMark
import io.legado.app.core.host.skeletonpulse.PulseState
import io.legado.app.core.host.skeletonpulse.SkeletonpulseHost
import io.legado.app.core.host.skeletonpulse.SkeletonpulseStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * skeletonpulse 脉冲相位纯 JVM 单测。
 *
 * 覆盖：三角波上升 / 顶点 / 下降 / 跨周期连续、周期非法 Failed、未装配推进拦截、
 * 时钟回拨 Degraded、复位、比例极值、统计对账。比例与周期数断言到具体整数。
 */
class SkeletonpulseHostTest {

    private fun host(): SkeletonpulseHost = SkeletonpulseHost()

    private fun snap(result: io.legado.app.core.host.skeletonpulse.PulseResult): PulseState =
        when (result.state) {
            is PulseHostState.Ready -> result.state.snapshot
            is PulseHostState.Degraded -> result.state.snapshot
            is PulseHostState.Empty -> result.state.snapshot
            is PulseHostState.Failed -> result.state.snapshot
        }

    // 正例①：装配时刻相位为零，比例 0，周期数 0。
    @Test
    fun `arm at zero starts dark`() {
        val h = host()
        val result = h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val state = snap(result)
        assertTrue(result.state is PulseHostState.Ready)
        assertEquals(0, state.ratio)
        assertEquals(0L, state.cycle)
        assertEquals(1000L, state.periodMs)
    }

    // 正例②：半周期前四分之一处，比例 500。
    @Test
    fun `quarter phase ratio five hundred`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val result = h.accept(PulseEvent.Tick(250L))
        assertEquals(500, snap(result).ratio)
    }

    // 正例③：半周期处到达最亮，比例 1000。
    @Test
    fun `half phase peaks at thousand`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val result = h.accept(PulseEvent.Tick(500L))
        assertEquals(1000, snap(result).ratio)
        assertEquals(1000, h.stats().maxRatio)
    }

    // 正例④：四分之三处回落至 500。
    @Test
    fun `three quarter phase falls back`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val result = h.accept(PulseEvent.Tick(750L))
        assertEquals(500, snap(result).ratio)
    }

    // 边界⑤：整周期处比例回到 0，周期数进一，跨周期不跳变。
    @Test
    fun `cycle boundary returns to zero`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val result = h.accept(PulseEvent.Tick(1000L))
        val state = snap(result)
        assertEquals(0, state.ratio)
        assertEquals(1L, state.cycle)
    }

    // 正例⑥：第二周期四分之一处仍为 500，周期数 1。
    @Test
    fun `second quarter repeats wave`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val result = h.accept(PulseEvent.Tick(1250L))
        val state = snap(result)
        assertEquals(500, state.ratio)
        assertEquals(1L, state.cycle)
    }

    // 非法⑦：周期为 0 进入 Failed，计 rejected，原因码 periodOutOfRange。
    @Test
    fun `zero period fails`() {
        val h = host()
        val result = h.accept(PulseEvent.Arm(0L, 0L, 100L))
        assertTrue(result.state is PulseHostState.Failed)
        assertEquals("periodOutOfRange", (result.state as PulseHostState.Failed).reasonCode)
        assertEquals(PulseMark.INVALID, result.mark)
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑧：未装配时推进相位被拦截，状态保持 Empty。
    @Test
    fun `tick before arm rejected`() {
        val h = host()
        val result = h.accept(PulseEvent.Tick(200L))
        assertEquals(PulseMark.INVALID, result.mark)
        assertEquals("notArmed", result.reasonCode)
        assertTrue(result.state is PulseHostState.Empty)
    }

    // 边界⑨：回执早于零点（时钟回拨）落 Degraded，相位钳到 0。
    @Test
    fun `clock skew degrades`() {
        val h = host()
        val result = h.accept(PulseEvent.Arm(1000L, 1000L, 500L))
        assertTrue(result.state is PulseHostState.Degraded)
        assertEquals(0, snap(result).ratio)
    }

    // 边界⑩：Reset 回到空闲态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        h.accept(PulseEvent.Tick(300L))
        h.accept(PulseEvent.Reset)
        assertTrue(h.state() is PulseHostState.Empty)
        assertTrue(h.stats().events >= 3)
        assertEquals(1L, h.stats().ticks)
    }

    // 正例⑪：观测比例极值落进 min / max 计数。
    @Test
    fun `ratio extremes recorded`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        h.accept(PulseEvent.Tick(250L))
        h.accept(PulseEvent.Tick(500L))
        h.accept(PulseEvent.Tick(750L))
        assertEquals(0, h.stats().minRatio)
        assertEquals(1000, h.stats().maxRatio)
    }

    // 边界⑫：两千毫秒周期，半周期处仍到最亮。
    @Test
    fun `two thousand period peaks at half`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 2000L, 0L))
        val result = h.accept(PulseEvent.Tick(1000L))
        assertEquals(1000, snap(result).ratio)
    }

    // 非法⑬：负周期同样进入 Failed。
    @Test
    fun `negative period fails`() {
        val h = host()
        val result = h.accept(PulseEvent.Arm(0L, -5L, 100L))
        assertTrue(result.state is PulseHostState.Failed)
        assertEquals(1L, h.stats().rejected)
    }

    // 对账⑭：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(PulseEvent.Arm(0L, 1000L, 0L))
        val stats: SkeletonpulseStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "ticks", "minRatio", "maxRatio"),
            stats.snapshot().keys,
        )
        assertFalse(SkeletonpulseStats.Empty === stats)
        assertEquals(1000, SkeletonpulseStats.Empty.snapshot()["minRatio"])
    }
}
