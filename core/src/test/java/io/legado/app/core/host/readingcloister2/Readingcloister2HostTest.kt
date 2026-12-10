package io.legado.app.core.host.readingcloister2

import io.legado.app.core.host.readingcloister2.Readingcloister2Event
import io.legado.app.core.host.readingcloister2.Readingcloister2Host
import io.legado.app.core.host.readingcloister2.Readingcloister2Mark
import io.legado.app.core.host.readingcloister2.Readingcloister2Stage
import io.legado.app.core.host.readingcloister2.Readingcloister2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读双廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingcloister2HostTest {

    @Test
    fun `fresh host starts empty with zero connectivity and no detour`() {
        val h = Readingcloister2Host()
        assertEquals(Readingcloister2Stage.Empty, h.stage)
        assertEquals(0f, h.state.connectivity, 1e-4f)
        assertFalse(h.state.detour)
    }

    @Test
    fun `set gap seeds condition and leaves host non empty`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        assertTrue(h.stage != Readingcloister2Stage.Empty)
        assertEquals(1000f, h.state.spec.corridorGapDp, 1e-4f)
    }

    @Test
    fun `minimum gap and maximum bridges reach high connectivity without detour`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(400f))
        h.dispatch(Readingcloister2Event.SetBridges(6))
        // 6/6×0.7 + (1−400/2000)×0.3 = 0.7 + 0.24 = 0.94，不判绕远。
        assertEquals(0.94f, h.state.connectivity, 1e-3f)
        assertFalse(h.state.detour)
        assertEquals(Readingcloister2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `widest gap and zero bridges yield zero connectivity and detour`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(2000f))
        h.dispatch(Readingcloister2Event.SetBridges(0))
        // 0×0.7 + (1−2000/2000)×0.3 = 0.0，连通度 0 < 0.25 判绕远。
        assertEquals(0f, h.state.connectivity, 1e-4f)
        assertTrue(h.state.detour)
        assertEquals(1, h.stats.detourCount)
        assertEquals(Readingcloister2Mark.DETOUR, h.lastMark)
        assertEquals(Readingcloister2Stage.Degraded, h.stage)
    }

    @Test
    fun `two bridges at widest gap detours`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(2000f))
        h.dispatch(Readingcloister2Event.SetBridges(2))
        // 2/6×0.7 + 0 = 0.2333，低于 0.25 判绕远。
        assertEquals(0.2333f, h.state.connectivity, 1e-3f)
        assertTrue(h.state.detour)
        assertEquals(1, h.stats.detourCount)
    }

    @Test
    fun `three bridges at widest gap does not detour`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(2000f))
        h.dispatch(Readingcloister2Event.SetBridges(3))
        // 3/6×0.7 = 0.35，不低于 0.25，闸门严格小于不成立。
        assertEquals(0.35f, h.state.connectivity, 1e-3f)
        assertFalse(h.state.detour)
    }

    @Test
    fun `gap below four hundred clamps to four hundred`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(100f))
        assertEquals(400f, h.state.spec.corridorGapDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingcloister2Mark.CLAMPED, h.lastMark)
        assertEquals(Readingcloister2Stage.Degraded, h.stage)
    }

    @Test
    fun `gap above two thousand clamps to two thousand`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(2600f))
        assertEquals(2000f, h.state.spec.corridorGapDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bridges below zero clamp to zero`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        h.dispatch(Readingcloister2Event.SetBridges(-2))
        assertEquals(0, h.state.spec.bridgeCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingcloister2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `bridges above six clamp to six`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        h.dispatch(Readingcloister2Event.SetBridges(9))
        assertEquals(6, h.state.spec.bridgeCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same gap and bridges is idempotent`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        h.dispatch(Readingcloister2Event.SetBridges(3))
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        h.dispatch(Readingcloister2Event.SetBridges(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(Readingcloister2Mark.IDEMPOTENT, h.lastMark)
        // 3/6×0.7 + (1−1000/2000)×0.3 = 0.35 + 0.15 = 0.5。
        assertEquals(0.5f, h.state.connectivity, 1e-3f)
    }

    @Test
    fun `bridges before gap are rejected and stay empty`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetBridges(3))
        assertEquals(Readingcloister2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingcloister2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed and later events are rejected`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        h.dispatch(Readingcloister2Event.SetGap(Float.NaN))
        assertEquals(Readingcloister2Stage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(Readingcloister2Event.SetGap(1500f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingcloister2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite gap enters failed`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(Float.POSITIVE_INFINITY))
        assertEquals(Readingcloister2Stage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(400f))
        h.dispatch(Readingcloister2Event.SetBridges(6))
        h.dispatch(Readingcloister2Event.Reset)
        assertEquals(Readingcloister2Stage.Empty, h.stage)
        assertEquals(0f, h.state.connectivity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(100f))
        h.dispatch(Readingcloister2Event.SetGap(400f))
        assertEquals(Readingcloister2Stage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(100f))
        h.dispatch(Readingcloister2Event.SetBridges(3))
        h.dispatch(Readingcloister2Event.SetBridges(3))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = Readingcloister2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(1000f))
        h.dispatch(Readingcloister2Event.SetBridges(3))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设廊距、连桥未设取 0，连通度 = 0×0.7 + (1−400/2000)×0.3 = 0.24，不判绕远。
    @Test
    fun `gap only blends zero bridge part`() {
        val h = Readingcloister2Host()
        h.dispatch(Readingcloister2Event.SetGap(400f))
        assertEquals(0.24f, h.state.connectivity, 1e-3f)
        assertFalse(h.state.detour)
    }
}
