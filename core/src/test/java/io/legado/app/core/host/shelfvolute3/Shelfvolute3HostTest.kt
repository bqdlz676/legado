package io.legado.app.core.host.shelfvolute3

import io.legado.app.core.host.shelfvolute3.Shelfvolute3Event
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Host
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Mark
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Stage
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 涡卷饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfvolute3HostTest {

    @Test
    fun `fresh host starts empty with zero coil and not loose`() {
        val h = Shelfvolute3Host()
        assertEquals(Shelfvolute3Stage.Empty, h.stage)
        assertEquals(0f, h.state.coil, 1e-6f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `eight turns and one twenty depth computes full coil`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(8))
        h.dispatch(Shelfvolute3Event.SetDepth(120))
        assertEquals(1f, h.state.coil, 1e-6f)
        assertEquals(Shelfvolute3Stage.Ready, h.stage)
    }

    @Test
    fun `one turn and ten depth computes low coil`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(1))
        h.dispatch(Shelfvolute3Event.SetDepth(10))
        assertEquals(0.1063f, h.state.coil, 1e-3f)
    }

    @Test
    fun `four turns and sixty depth computes half coil`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(4))
        h.dispatch(Shelfvolute3Event.SetDepth(60))
        assertEquals(0.5f, h.state.coil, 1e-6f)
    }

    @Test
    fun `two turns marks loose and counts`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(2))
        assertTrue(h.state.loose)
        assertEquals(1, h.stats.looseCount)
        assertEquals(Shelfvolute3Mark.LOOSE, h.lastMark)
        assertEquals(Shelfvolute3Stage.Degraded, h.stage)
    }

    @Test
    fun `second depth dispatch does not double count loose`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(2))
        h.dispatch(Shelfvolute3Event.SetDepth(10))
        assertEquals(1, h.stats.looseCount)
        h.dispatch(Shelfvolute3Event.SetDepth(60))
        assertEquals(1, h.stats.looseCount)
    }

    @Test
    fun `three turns stays not loose`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(3))
        assertFalse(h.state.loose)
        assertEquals(0, h.stats.looseCount)
    }

    @Test
    fun `turns below one clamps to one`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(0))
        assertEquals(1, h.state.spec.turns)
        assertEquals(1, h.stats.clampedCount)
        // mark 优先级 loose 先于 clamped（Host.kt:131-134）：turns 钳到 1<LOOSE_BELOW=3 同时 loose=true，标记取 LOOSE；clampedCount=1/Degraded 保留。
        assertEquals(Shelfvolute3Mark.LOOSE, h.lastMark)
        assertEquals(Shelfvolute3Stage.Degraded, h.stage)
    }

    @Test
    fun `turns above eight clamps to eight`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(9))
        assertEquals(8, h.state.spec.turns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below ten clamps to ten`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(4))
        h.dispatch(Shelfvolute3Event.SetDepth(5))
        assertEquals(10, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above one twenty clamps to one twenty`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(4))
        h.dispatch(Shelfvolute3Event.SetDepth(200))
        assertEquals(120, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting depth before turns stays empty and rejected`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetDepth(60))
        assertEquals(Shelfvolute3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfvolute3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical turns is idempotent`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(4))
        h.dispatch(Shelfvolute3Event.SetDepth(60))
        h.dispatch(Shelfvolute3Event.SetTurns(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfvolute3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical depth is idempotent`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(4))
        h.dispatch(Shelfvolute3Event.SetDepth(60))
        h.dispatch(Shelfvolute3Event.SetDepth(60))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfvolute3Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(0))
        h.dispatch(Shelfvolute3Event.SetDepth(200))
        h.dispatch(Shelfvolute3Event.Reset)
        assertEquals(Shelfvolute3Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfvolute3Host()
        h.dispatch(Shelfvolute3Event.SetTurns(9))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfvolute3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
