package io.legado.app.core.host.inkstain

import io.legado.app.core.host.inkstain.InkstainEvent
import io.legado.app.core.host.inkstain.InkstainHost
import io.legado.app.core.host.inkstain.InkstainMark
import io.legado.app.core.host.inkstain.InkstainStage
import io.legado.app.core.host.inkstain.InkstainStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸上墨渍状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkstainHostTest {

    @Test
    fun `fresh host starts empty with zero spread and not bleeding through`() {
        val h = InkstainHost()
        assertEquals(InkstainStage.Empty, h.stage)
        assertEquals(0f, h.state.spread, 1e-4f)
        assertFalse(h.state.bleedThrough)
    }

    @Test
    fun `set drop seeds condition and lands ready`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(1f))
        assertEquals(InkstainStage.Ready, h.stage)
        assertEquals(0.125f, h.state.spread, 1e-4f)
        assertFalse(h.state.bleedThrough)
    }

    @Test
    fun `drop below two tenths clamps to two tenths and counts clamped`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(0.1f))
        assertEquals(0.2f, h.state.spec.dropRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkstainMark.CLAMPED, h.lastMark)
        assertEquals(InkstainStage.Degraded, h.stage)
    }

    @Test
    fun `drop above eight clamps to eight`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(12f))
        assertEquals(8f, h.state.spec.dropRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `absorb above one clamps to one`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(1f))
        h.dispatch(InkstainEvent.SetAbsorb(1.5f))
        assertEquals(1f, h.state.spec.absorb, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative absorb clamps to zero and counts clamped`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(1f))
        h.dispatch(InkstainEvent.SetAbsorb(-0.5f))
        assertEquals(0f, h.state.spec.absorb, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkstainMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `big drop on thirsty paper bleeds through and counts bleed through`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(4f))
        h.dispatch(InkstainEvent.SetAbsorb(1f))
        assertTrue(h.state.bleedThrough)
        assertEquals(1f, h.state.spread, 1e-4f)
        assertEquals(1, h.stats.bleedThroughCount)
        assertEquals(InkstainMark.BLEED_THROUGH, h.lastMark)
        assertEquals(InkstainStage.Degraded, h.stage)
    }

    @Test
    fun `small drop keeps low spread`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(1f))
        h.dispatch(InkstainEvent.SetAbsorb(0f))
        assertFalse(h.state.bleedThrough)
        assertEquals(0.125f, h.state.spread, 1e-3f)
    }

    @Test
    fun `drop times absorb sum exactly five does not bleed through`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(5f))
        // 5 × (1 + 0) = 5，恰等于阈值，严格大于才透背。
        h.dispatch(InkstainEvent.SetAbsorb(0f))
        assertFalse(h.state.bleedThrough)
        assertEquals(0.625f, h.state.spread, 1e-4f)
    }

    @Test
    fun `repeating same drop and absorb is idempotent`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(2f))
        h.dispatch(InkstainEvent.SetAbsorb(0.5f))
        h.dispatch(InkstainEvent.SetAbsorb(0.5f))
        h.dispatch(InkstainEvent.SetDrop(2f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkstainMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set absorb before drop is rejected and stays empty`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetAbsorb(0.5f))
        assertEquals(InkstainStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkstainMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite drop enters failed and later events are rejected`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(Float.POSITIVE_INFINITY))
        assertEquals(InkstainStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkstainEvent.SetAbsorb(0.5f))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkstainMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(2f))
        h.dispatch(InkstainEvent.SetAbsorb(0.5f))
        h.dispatch(InkstainEvent.Reset)
        assertEquals(InkstainStage.Empty, h.stage)
        assertEquals(0f, h.state.spread, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(12f))
        h.dispatch(InkstainEvent.SetDrop(12f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkstainStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names drop field`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(Float.NaN))
        assertTrue(h.reason!!.contains("墨点半径"))
    }

    @Test
    fun `failed reason names absorb field`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(1f))
        h.dispatch(InkstainEvent.SetAbsorb(Float.NaN))
        assertTrue(h.reason!!.contains("吸墨性"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkstainHost()
        h.dispatch(InkstainEvent.SetDrop(Float.POSITIVE_INFINITY))
        h.dispatch(InkstainEvent.Reset)
        assertEquals(InkstainStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkstainMark.PLAIN, h.lastMark)
    }
}
