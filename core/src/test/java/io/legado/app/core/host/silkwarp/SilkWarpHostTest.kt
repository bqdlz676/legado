package io.legado.app.core.host.silkwarp

import io.legado.app.core.host.silkwarp.SilkWarpEvent
import io.legado.app.core.host.silkwarp.SilkWarpHost
import io.legado.app.core.host.silkwarp.SilkWarpStage
import io.legado.app.core.host.silkwarp.SilkWarpStats
import io.legado.app.core.host.silkwarp.WarpSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 经线密度状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilkWarpHostTest {

    private fun hostWith(density: Int, width: Int, nowMs: Long = 1000L): SilkWarpHost {
        val h = SilkWarpHost()
        h.dispatch(SilkWarpEvent.SetLoom(WarpSpec(density, width), nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with zero fallback state`() {
        val h = SilkWarpHost()
        assertEquals(SilkWarpStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.tailRemainder)
        assertEquals(false, h.state.needSupplement)
    }

    @Test
    fun `total warp equals density times width`() {
        val h = hostWith(density = 3, width = 2)
        assertEquals(6, h.state.total)
        assertEquals(3, h.state.density)
        assertEquals(2, h.state.width)
    }

    @Test
    fun `spacing and tail remainder match integer division`() {
        val h = hostWith(density = 3, width = 2)
        assertEquals(3, h.state.spacing)
        assertEquals(2, h.state.tailRemainder)
        assertEquals(true, h.state.needSupplement)
    }

    @Test
    fun `no supplement when tail below half spacing`() {
        val h = hostWith(density = 2, width = 3)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.tailRemainder)
        assertEquals(false, h.state.needSupplement)
    }

    @Test
    fun `zero density lands empty and counts invalid`() {
        val h = hostWith(density = 0, width = 4)
        assertEquals(SilkWarpStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.total)
    }

    @Test
    fun `zero width lands empty and counts invalid`() {
        val h = hostWith(density = 6, width = 0)
        assertEquals(SilkWarpStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.spacing)
    }

    @Test
    fun `negative density fails with reason`() {
        val h = SilkWarpHost()
        h.dispatch(SilkWarpEvent.SetLoom(WarpSpec(-1, 4), 1000L))
        assertEquals(SilkWarpStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails with reason`() {
        val h = SilkWarpHost()
        h.dispatch(SilkWarpEvent.SetLoom(WarpSpec(6, -2), 1000L))
        assertEquals(SilkWarpStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `density over max clamps and lands degraded`() {
        val h = hostWith(density = 10000, width = 5)
        assertEquals(SilkWarpStage.Degraded, h.stage)
        assertEquals(9999, h.state.density)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width over max clamps and keeps clamped mark`() {
        val h = hostWith(density = 2, width = 10000)
        assertEquals(9999, h.state.width)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SilkWarpStage.Degraded, h.stage)
    }

    @Test
    fun `further events are rejected after failed`() {
        val h = SilkWarpHost()
        h.dispatch(SilkWarpEvent.SetLoom(WarpSpec(-3, 4), 1000L))
        h.dispatch(SilkWarpEvent.SetLoom(WarpSpec(3, 2), 2000L))
        assertEquals(SilkWarpStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns empty and keeps cumulative stats`() {
        val h = hostWith(density = 3, width = 2)
        h.dispatch(SilkWarpEvent.Reset(3000L))
        assertEquals(SilkWarpStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertEquals(1, h.stats.successCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `last event ms is carried from input`() {
        val h = SilkWarpHost()
        h.dispatch(SilkWarpEvent.SetLoom(WarpSpec(3, 2), 42L))
        assertEquals(42L, h.stats.lastEventMs)
        h.dispatch(SilkWarpEvent.Reset(77L))
        assertEquals(77L, h.stats.lastEventMs)
    }

    @Test
    fun `clean spec lands ready with success count`() {
        val h = hostWith(density = 5, width = 4)
        assertEquals(SilkWarpStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `supplement count increments when root needed`() {
        val h = hostWith(density = 3, width = 2)
        assertEquals(1, h.stats.supplementCount)
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["supplementCount"])
        assertEquals(1L, snap["successCount"])
    }

    @Test
    fun `empty snapshot baseline is all zero`() {
        val snap = SilkWarpStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0L })
    }
}
