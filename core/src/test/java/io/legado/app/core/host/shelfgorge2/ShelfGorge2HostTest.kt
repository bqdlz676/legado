package io.legado.app.core.host.shelfgorge2

import io.legado.app.core.host.shelfgorge2.ShelfGorge2Host
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Event
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Mark
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Stage
import io.legado.app.core.host.shelfgorge2.Shelfgorge2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凹槽刻痕状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfGorge2HostTest {

    @Test
    fun `fresh host starts empty with zero incision and not shallow`() {
        val h = ShelfGorge2Host()
        assertEquals(Shelfgorge2Stage.Empty, h.stage)
        assertEquals(0f, h.state.incision, 1e-6f)
        assertFalse(h.state.shallow)
    }

    @Test
    fun `set groove only lands ready with groove stored`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        assertEquals(Shelfgorge2Stage.Ready, h.stage)
        assertEquals(20, h.state.spec.grooveMm)
        assertEquals(0f, h.state.incision, 1e-6f)
    }

    @Test
    fun `full groove and full depth computes full incision`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(40))
        h.dispatch(Shelfgorge2Event.SetDepth(30))
        assertEquals(1f, h.state.incision, 1e-6f)
        assertEquals(Shelfgorge2Stage.Ready, h.stage)
    }

    @Test
    fun `minimum groove and minimum depth computes low incision`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(3))
        h.dispatch(Shelfgorge2Event.SetDepth(2))
        assertEquals(0.0708f, h.state.incision, 1e-3f)
    }

    @Test
    fun `mid groove and mid depth computes half incision`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        h.dispatch(Shelfgorge2Event.SetDepth(16))
        assertEquals(0.5167f, h.state.incision, 1e-3f)
    }

    @Test
    fun `depth below eight marks shallow and counts`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        h.dispatch(Shelfgorge2Event.SetDepth(7))
        assertTrue(h.state.shallow)
        assertEquals(1, h.stats.shallowCount)
        assertEquals(Shelfgorge2Stage.Degraded, h.stage)
        assertEquals(Shelfgorge2Mark.SHALLOW, h.lastMark)
    }

    @Test
    fun `depth at eight stays not shallow`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        h.dispatch(Shelfgorge2Event.SetDepth(8))
        assertFalse(h.state.shallow)
        assertEquals(0, h.stats.shallowCount)
    }

    @Test
    fun `groove below three and above forty both clamp`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(-1))
        assertEquals(3, h.state.spec.grooveMm)
        h.dispatch(Shelfgorge2Event.SetGroove(45))
        assertEquals(40, h.state.spec.grooveMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfgorge2Stage.Degraded, h.stage)
    }

    @Test
    fun `depth below two and above thirty both clamp`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        h.dispatch(Shelfgorge2Event.SetDepth(0))
        assertEquals(2, h.state.spec.depthMm)
        h.dispatch(Shelfgorge2Event.SetDepth(35))
        assertEquals(30, h.state.spec.depthMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth before groove is rejected and stays empty`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetDepth(16))
        assertEquals(Shelfgorge2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfgorge2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeated same groove is idempotent and state unchanged`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        val before = h.state.incision
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfgorge2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.incision, 1e-6f)
        assertEquals(20, h.state.spec.grooveMm)
    }

    @Test
    fun `repeated same depth is idempotent`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        h.dispatch(Shelfgorge2Event.SetDepth(16))
        h.dispatch(Shelfgorge2Event.SetDepth(16))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(16, h.state.spec.depthMm)
    }

    @Test
    fun `groove set alone does not misjudge shallow from default depth`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(3))
        assertFalse(h.state.shallow)
        assertEquals(0, h.stats.shallowCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(-1))
        h.dispatch(Shelfgorge2Event.SetDepth(35))
        h.dispatch(Shelfgorge2Event.Reset)
        assertEquals(Shelfgorge2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.grooveMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfgorge2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped groove mark precedes plain and success counted once`() {
        val h = ShelfGorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(45))
        assertEquals(Shelfgorge2Mark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `second groove dispatch does not double count shallow`() {
        val h = Shelfgorge2Host()
        h.dispatch(Shelfgorge2Event.SetGroove(20))
        h.dispatch(Shelfgorge2Event.SetDepth(7))
        assertEquals(1, h.stats.shallowCount)
        h.dispatch(Shelfgorge2Event.SetGroove(10))
        assertEquals(1, h.stats.shallowCount)
    }
}
