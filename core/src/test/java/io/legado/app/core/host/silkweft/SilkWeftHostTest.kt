package io.legado.app.core.host.silkweft

import io.legado.app.core.host.silkweft.SilkWeftEvent
import io.legado.app.core.host.silkweft.SilkWeftHost
import io.legado.app.core.host.silkweft.SilkWeftStage
import io.legado.app.core.host.silkweft.SilkWeftStats
import io.legado.app.core.host.silkweft.WeftSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纬线密度状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilkWeftHostTest {

    private fun hostWith(density: Int, length: Int, nowMs: Long = 1000L): SilkWeftHost {
        val h = SilkWeftHost()
        h.dispatch(SilkWeftEvent.SetLoom(WeftSpec(density, length), nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with zero fallback state`() {
        val h = SilkWeftHost()
        assertEquals(SilkWeftStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertEquals(0, h.state.perLi)
        assertEquals(false, h.state.needSelvage)
    }

    @Test
    fun `total weft equals density times length`() {
        val h = hostWith(density = 120, length = 4)
        assertEquals(480, h.state.total)
        assertEquals(120, h.state.density)
        assertEquals(4, h.state.length)
    }

    @Test
    fun `per li count and remainder match division`() {
        val h = hostWith(density = 120, length = 4)
        assertEquals(1, h.state.perLi)
        assertEquals(20, h.state.perLiRemainder)
    }

    @Test
    fun `selvage needed when total below minimum`() {
        val h = hostWith(density = 2, length = 5)
        assertEquals(10, h.state.total)
        assertEquals(0, h.state.perLi)
        assertEquals(true, h.state.needSelvage)
        assertEquals(1, h.stats.selvageCount)
    }

    @Test
    fun `selvage needed when per li density zero`() {
        val h = hostWith(density = 50, length = 1)
        assertEquals(50, h.state.total)
        assertEquals(0, h.state.perLi)
        assertEquals(true, h.state.needSelvage)
    }

    @Test
    fun `no selvage for dense long length`() {
        val h = hostWith(density = 120, length = 4)
        assertEquals(false, h.state.needSelvage)
        assertEquals(0, h.stats.selvageCount)
    }

    @Test
    fun `zero density lands empty and counts invalid`() {
        val h = hostWith(density = 0, length = 6)
        assertEquals(SilkWeftStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.total)
    }

    @Test
    fun `zero length lands empty and counts invalid`() {
        val h = hostWith(density = 60, length = 0)
        assertEquals(SilkWeftStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.perLi)
    }

    @Test
    fun `negative density fails with reason`() {
        val h = SilkWeftHost()
        h.dispatch(SilkWeftEvent.SetLoom(WeftSpec(-2, 6), 1000L))
        assertEquals(SilkWeftStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative length fails with reason`() {
        val h = SilkWeftHost()
        h.dispatch(SilkWeftEvent.SetLoom(WeftSpec(60, -3), 1000L))
        assertEquals(SilkWeftStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `density over max clamps and lands degraded`() {
        val h = hostWith(density = 10000, length = 5)
        assertEquals(SilkWeftStage.Degraded, h.stage)
        assertEquals(9999, h.state.density)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `further events are rejected after failed`() {
        val h = SilkWeftHost()
        h.dispatch(SilkWeftEvent.SetLoom(WeftSpec(-2, 6), 1000L))
        h.dispatch(SilkWeftEvent.SetLoom(WeftSpec(120, 4), 2000L))
        assertEquals(SilkWeftStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns empty and keeps cumulative stats`() {
        val h = hostWith(density = 120, length = 4)
        h.dispatch(SilkWeftEvent.Reset(3000L))
        assertEquals(SilkWeftStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertEquals(1, h.stats.successCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `last event ms is carried from input`() {
        val h = SilkWeftHost()
        h.dispatch(SilkWeftEvent.SetLoom(WeftSpec(120, 4), 55L))
        assertEquals(55L, h.stats.lastEventMs)
        h.dispatch(SilkWeftEvent.Reset(88L))
        assertEquals(88L, h.stats.lastEventMs)
    }

    @Test
    fun `clean spec lands ready with success count`() {
        val h = hostWith(density = 150, length = 6)
        assertEquals(SilkWeftStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot and empty baseline`() {
        val h = hostWith(density = 2, length = 5)
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["selvageCount"])
        assertEquals(1L, snap["successCount"])
        val emptySnap = SilkWeftStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
