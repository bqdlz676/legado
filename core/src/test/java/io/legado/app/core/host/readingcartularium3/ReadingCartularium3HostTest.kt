package io.legado.app.core.host.readingcartularium3

import io.legado.app.core.host.readingcartularium3.Readingcartularium3Event
import io.legado.app.core.host.readingcartularium3.ReadingCartularium3Host
import io.legado.app.core.host.readingcartularium3.Readingcartularium3Mark
import io.legado.app.core.host.readingcartularium3.Readingcartularium3Stage
import io.legado.app.core.host.readingcartularium3.ReadingCartularium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文书库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingCartularium3HostTest {

    @Test
    fun `fresh host starts empty with zero archive and not cramped`() {
        val h = ReadingCartularium3Host()
        assertEquals(Readingcartularium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.archive, 1e-6f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set drawers lands ready with configured drawers`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        assertEquals(Readingcartularium3Stage.Ready, h.stage)
        assertEquals(12, h.state.spec.drawers)
    }

    @Test
    fun `full drawers and full counter compute full archive`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(30))
        h.dispatch(Readingcartularium3Event.SetCounter(3600))
        assertEquals(1f, h.state.archive, 1e-6f)
        assertEquals(Readingcartularium3Stage.Ready, h.stage)
    }

    @Test
    fun `minimum drawers and minimum counter compute low archive`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(4))
        h.dispatch(Readingcartularium3Event.SetCounter(1200))
        assertEquals(0.2334f, h.state.archive, 1e-3f)
    }

    @Test
    fun `mid drawers and mid counter compute mid archive`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        assertEquals(0.5333f, h.state.archive, 1e-3f)
    }

    @Test
    fun `drawers below four and above thirty both clamp`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(1))
        assertEquals(4, h.state.spec.drawers)
        h.dispatch(Readingcartularium3Event.SetDrawers(40))
        assertEquals(30, h.state.spec.drawers)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingcartularium3Stage.Degraded, h.stage)
    }

    @Test
    fun `counter below twelve hundred and above thirty six hundred both clamp`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(800))
        assertEquals(1200, h.state.spec.counterMm)
        h.dispatch(Readingcartularium3Event.SetCounter(4200))
        assertEquals(3600, h.state.spec.counterMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow counter marks cramped and counts`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(1500))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(Readingcartularium3Stage.Degraded, h.stage)
        assertEquals(Readingcartularium3Mark.CRAMPED, h.lastMark)
    }

    @Test
    fun `counter at sixteen hundred stays not cramped`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(1600))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `repeated same drawers is idempotent and state unchanged`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        val before = h.state.archive
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingcartularium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.archive, 1e-6f)
        assertEquals(12, h.state.spec.drawers)
    }

    @Test
    fun `repeated same counter is idempotent`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2400, h.state.spec.counterMm)
    }

    @Test
    fun `counter before drawers is rejected and stays empty`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        assertEquals(Readingcartularium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingcartularium3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.counterMm)
    }

    @Test
    fun `cramped is not judged before counter setter succeeds`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(1))
        h.dispatch(Readingcartularium3Event.SetCounter(800))
        h.dispatch(Readingcartularium3Event.Reset)
        assertEquals(Readingcartularium3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.drawers)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingCartularium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `cramped clears when counter widened`() {
        val h = ReadingCartularium3Host()
        h.dispatch(Readingcartularium3Event.SetDrawers(12))
        h.dispatch(Readingcartularium3Event.SetCounter(1500))
        assertTrue(h.state.cramped)
        h.dispatch(Readingcartularium3Event.SetCounter(2400))
        assertFalse(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(0.5333f, h.state.archive, 1e-3f)
        assertEquals(Readingcartularium3Stage.Degraded, h.stage)
    }
}
