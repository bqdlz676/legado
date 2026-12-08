package io.legado.app.core.host.readingphrontisterion2

import io.legado.app.core.host.readingphrontisterion2.ReadingPhrontisterion2Host
import io.legado.app.core.host.readingphrontisterion2.ReadingPhrontisterion2Stats
import io.legado.app.core.host.readingphrontisterion2.Readingphrontisterion2Event
import io.legado.app.core.host.readingphrontisterion2.Readingphrontisterion2Mark
import io.legado.app.core.host.readingphrontisterion2.Readingphrontisterion2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 思辨堂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingPhrontisterion2HostTest {

    @Test
    fun `fresh host starts empty with zero studious and not hushed`() {
        val h = ReadingPhrontisterion2Host()
        assertEquals(Readingphrontisterion2Stage.Empty, h.stage)
        assertEquals(0f, h.state.studious, 1e-6f)
        assertFalse(h.state.hushed)
    }

    @Test
    fun `set desks lands ready with configured desks`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        assertEquals(Readingphrontisterion2Stage.Ready, h.stage)
        assertEquals(18, h.state.spec.desks)
    }

    @Test
    fun `full desks and full hall compute full studious`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        h.dispatch(Readingphrontisterion2Event.SetHall(6000))
        assertEquals(1f, h.state.studious, 1e-6f)
        assertEquals(Readingphrontisterion2Stage.Ready, h.stage)
    }

    @Test
    fun `minimum desks and minimum hall compute low studious`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(3))
        h.dispatch(Readingphrontisterion2Event.SetHall(1500))
        assertEquals(0.2125f, h.state.studious, 1e-3f)
    }

    @Test
    fun `mid values compute mid studious`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(9))
        h.dispatch(Readingphrontisterion2Event.SetHall(3750))
        assertEquals(0.5688f, h.state.studious, 1e-3f)
    }

    @Test
    fun `desks below three and above eighteen both clamp`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(1))
        assertEquals(3, h.state.spec.desks)
        h.dispatch(Readingphrontisterion2Event.SetDesks(25))
        assertEquals(18, h.state.spec.desks)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingphrontisterion2Stage.Degraded, h.stage)
    }

    @Test
    fun `hall below fifteen hundred and above six thousand both clamp`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        h.dispatch(Readingphrontisterion2Event.SetHall(1000))
        assertEquals(1500, h.state.spec.hallMm)
        h.dispatch(Readingphrontisterion2Event.SetHall(8000))
        assertEquals(6000, h.state.spec.hallMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow hall marks hushed and counts`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        h.dispatch(Readingphrontisterion2Event.SetHall(1800))
        assertTrue(h.state.hushed)
        assertEquals(1, h.stats.hushedCount)
        assertEquals(Readingphrontisterion2Stage.Degraded, h.stage)
        assertEquals(Readingphrontisterion2Mark.HUSHED, h.lastMark)
    }

    @Test
    fun `hall at two thousand stays not hushed`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        h.dispatch(Readingphrontisterion2Event.SetHall(2000))
        assertFalse(h.state.hushed)
        assertEquals(0, h.stats.hushedCount)
    }

    @Test
    fun `repeated same desks is idempotent and state unchanged`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        val before = h.state.studious
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingphrontisterion2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.studious, 1e-6f)
        assertEquals(18, h.state.spec.desks)
    }

    @Test
    fun `repeated same hall is idempotent`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        h.dispatch(Readingphrontisterion2Event.SetHall(3750))
        h.dispatch(Readingphrontisterion2Event.SetHall(3750))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3750, h.state.spec.hallMm)
    }

    @Test
    fun `hall before desks is rejected and stays empty`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetHall(3750))
        assertEquals(Readingphrontisterion2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingphrontisterion2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.hallMm)
    }

    @Test
    fun `hushed is not judged before hall setter succeeds`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        assertFalse(h.state.hushed)
        assertEquals(0, h.stats.hushedCount)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        val successBefore = h.stats.successCount
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetHall(3750))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(1))
        h.dispatch(Readingphrontisterion2Event.SetHall(1000))
        h.dispatch(Readingphrontisterion2Event.Reset)
        assertEquals(Readingphrontisterion2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.desks)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingPhrontisterion2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设书案 + 设厅宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        h.dispatch(Readingphrontisterion2Event.SetHall(3750))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅书案 18、厅宽未设取 0，笃学 = 18/18×0.45 + 0/6000×0.55 = 0.45；厅宽未设前不判静穆。
    @Test
    fun `desks only blends zero hall part`() {
        val h = ReadingPhrontisterion2Host()
        h.dispatch(Readingphrontisterion2Event.SetDesks(18))
        assertEquals(0.45f, h.state.studious, 1e-4f)
        assertFalse(h.state.hushed)
    }
}
