package io.legado.app.core.host.silkgap

import io.legado.app.core.host.silkgap.GapSpec
import io.legado.app.core.host.silkgap.SilkGapEvent
import io.legado.app.core.host.silkgap.SilkGapHost
import io.legado.app.core.host.silkgap.SilkGapStage
import io.legado.app.core.host.silkgap.SilkGapStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 疏密均衡状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilkGapHostTest {

    private fun hostWith(warp: Int, weft: Int, tension: Int, nowMs: Long = 1000L): SilkGapHost {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(warp, weft, tension), nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with zero fallback state`() {
        val h = SilkGapHost()
        assertEquals(SilkGapStage.Empty, h.stage)
        assertEquals(0, h.state.diff)
        assertEquals(0, h.state.deformation)
        assertEquals(false, h.state.wrinkled)
    }

    @Test
    fun `diff is absolute difference between densities`() {
        val h = hostWith(warp = 120, weft = 80, tension = 500)
        assertEquals(40, h.state.diff)
    }

    @Test
    fun `deformation scales diff by tension over thousand`() {
        val h = hostWith(warp = 120, weft = 80, tension = 500)
        assertEquals(20, h.state.deformation)
    }

    @Test
    fun `small diff stays balanced and ready`() {
        val h = hostWith(warp = 120, weft = 80, tension = 500)
        assertEquals(false, h.state.wrinkled)
        assertEquals(SilkGapStage.Ready, h.stage)
        assertEquals(1, h.stats.balancedCount)
    }

    @Test
    fun `diff over three hundred wrinkles and lands degraded`() {
        val h = hostWith(warp = 500, weft = 100, tension = 600)
        assertEquals(400, h.state.diff)
        assertEquals(true, h.state.wrinkled)
        assertEquals(SilkGapStage.Degraded, h.stage)
        assertEquals(1, h.stats.wrinkledCount)
    }

    @Test
    fun `suggested tension drops twice diff from ceiling`() {
        val h = hostWith(warp = 500, weft = 100, tension = 600)
        assertEquals(200, h.state.suggestedTension)
    }

    @Test
    fun `suggested tension floors at zero for huge diff`() {
        val h = hostWith(warp = 950, weft = 50, tension = 1000)
        assertEquals(900, h.state.diff)
        assertEquals(0, h.state.suggestedTension)
    }

    @Test
    fun `suggested tension keeps ceiling when densities match`() {
        val h = hostWith(warp = 100, weft = 100, tension = 800)
        assertEquals(0, h.state.diff)
        assertEquals(1000, h.state.suggestedTension)
    }

    @Test
    fun `negative warp density fails with reason`() {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(-1, 80, 500), 1000L))
        assertEquals(SilkGapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative weft density fails with reason`() {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(120, -4, 500), 1000L))
        assertEquals(SilkGapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `tension below zero fails with reason`() {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(120, 80, -1), 1000L))
        assertEquals(SilkGapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `tension above thousand fails with reason`() {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(120, 80, 1001), 1000L))
        assertEquals(SilkGapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `further events are rejected after failed`() {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(-1, 80, 500), 1000L))
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(120, 80, 500), 2000L))
        assertEquals(SilkGapStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns empty and keeps cumulative stats`() {
        val h = hostWith(warp = 120, weft = 80, tension = 500)
        h.dispatch(SilkGapEvent.Reset(3000L))
        assertEquals(SilkGapStage.Empty, h.stage)
        assertEquals(0, h.state.diff)
        assertEquals(1, h.stats.successCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `last event ms is carried from input`() {
        val h = SilkGapHost()
        h.dispatch(SilkGapEvent.SetBalance(GapSpec(120, 80, 500), 64L))
        assertEquals(64L, h.stats.lastEventMs)
        h.dispatch(SilkGapEvent.Reset(91L))
        assertEquals(91L, h.stats.lastEventMs)
    }

    @Test
    fun `stats snapshot and empty baseline`() {
        val h = hostWith(warp = 500, weft = 100, tension = 600)
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["wrinkledCount"])
        assertEquals(1L, snap["successCount"])
        val emptySnap = SilkGapStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
