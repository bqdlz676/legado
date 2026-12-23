package io.legado.app.core.host.shelfcrepidoma3

import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Host
import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Mark
import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Stage
import io.legado.app.core.host.shelfcrepidoma3.ShelfCrepidoma3Stats
import io.legado.app.core.host.shelfcrepidoma3.Shelfcrepidoma3Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台基层状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfCrepidoma3HostTest {

    @Test
    fun `fresh host starts empty with zero footing and not chipped`() {
        val h = ShelfCrepidoma3Host()
        assertEquals(ShelfCrepidoma3Stage.Empty, h.stage)
        assertEquals(0f, h.state.footing, 1e-6f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `set courses lands ready with configured courses`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        assertEquals(ShelfCrepidoma3Stage.Ready, h.stage)
        assertEquals(4, h.state.spec.courses)
    }

    @Test
    fun `full courses and full plinth compute full footing`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(8))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(1000))
        assertEquals(1f, h.state.footing, 1e-6f)
        assertEquals(ShelfCrepidoma3Stage.Ready, h.stage)
    }

    @Test
    fun `one course and lowest plinth compute low footing`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(1))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(180))
        assertEquals(0.1553f, h.state.footing, 1e-3f)
    }

    @Test
    fun `mid values compute half footing`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(590))
        assertEquals(0.5495f, h.state.footing, 1e-3f)
    }

    @Test
    fun `courses below one and above eight both clamp`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(0))
        assertEquals(1, h.state.spec.courses)
        h.dispatch(Shelfcrepidoma3Event.SetCourses(12))
        assertEquals(8, h.state.spec.courses)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfCrepidoma3Stage.Degraded, h.stage)
    }

    @Test
    fun `plinth below one eighty and above one thousand both clamp`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(100))
        assertEquals(180, h.state.spec.plinthMm)
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(1500))
        assertEquals(1000, h.state.spec.plinthMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `thin plinth marks chipped and counts`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(240))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(ShelfCrepidoma3Stage.Degraded, h.stage)
        assertEquals(ShelfCrepidoma3Mark.CHIPPED, h.lastMark)
    }

    @Test
    fun `plinth at two sixty stays not chipped`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(260))
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `courses alone does not mark chipped before plinth set`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(1))
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `repeated same courses is idempotent and state unchanged`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        val before = h.state.footing
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfCrepidoma3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.footing, 1e-6f)
        assertEquals(4, h.state.spec.courses)
    }

    @Test
    fun `repeated same plinth is idempotent`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(590))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(590))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(590, h.state.spec.plinthMm)
    }

    @Test
    fun `set plinth before courses is rejected`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(590))
        assertEquals(ShelfCrepidoma3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfCrepidoma3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(0))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(1500))
        h.dispatch(Shelfcrepidoma3Event.Reset)
        assertEquals(ShelfCrepidoma3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.courses)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfCrepidoma3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped plinth still reads chipped after floor`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(100))
        assertEquals(180, h.state.spec.plinthMm)
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.chippedCount)
    }

    @Test
    fun `degraded stays sticky after later plain update`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetCourses(4))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(240))
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(590))
        assertEquals(ShelfCrepidoma3Stage.Degraded, h.stage)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `rejected event does not count as success`() {
        val h = ShelfCrepidoma3Host()
        h.dispatch(Shelfcrepidoma3Event.SetPlinth(240))
        assertEquals(0, h.stats.successCount)
        assertEquals(1, h.stats.rejectedCount)
    }
}
