package io.legado.app.core.host.readingsession

import io.legado.app.core.host.readingsession.ReadingSessionHost
import io.legado.app.core.host.readingsession.SessionEvent
import io.legado.app.core.host.readingsession.SessionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读会话状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 所有时间戳用固定 epoch 毫秒，不读系统时钟。
 */
class ReadingSessionHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingSessionHost()
        assertEquals(SessionStage.Empty, h.stage)
        assertNull(h.state.bookId)
        assertEquals(0L, h.state.activeMs)
        assertFalse(h.state.paused)
    }

    @Test
    fun `begin then end returns session duration`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 1_000L))
        val duration = h.endSession(2_600L)
        assertEquals(1_600L, duration)
        assertNull(h.state.bookId)
    }

    @Test
    fun `turn page increments page count`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.TurnPage)
        h.dispatch(SessionEvent.TurnPage)
        assertEquals(2, h.state.pagesTurned)
    }

    @Test
    fun `turn page while paused is rejected`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.Pause(1_000L))
        h.dispatch(SessionEvent.TurnPage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.pagesTurned)
    }

    @Test
    fun `turn page before begin is rejected`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.TurnPage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `pause accrues open segment into activeMs`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.Pause(5_000L))
        assertEquals(5_000L, h.state.activeMs)
        assertTrue(h.state.paused)
    }

    @Test
    fun `resume resets timing start`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.Pause(3_000L))
        h.dispatch(SessionEvent.Resume(3_000L))
        assertFalse(h.state.paused)
        h.dispatch(SessionEvent.Pause(5_000L))
        assertEquals(5_000L, h.state.activeMs)
    }

    @Test
    fun `repeated pause while paused is idempotent`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.Pause(2_000L))
        val before = h.state.activeMs
        h.dispatch(SessionEvent.Pause(4_000L))
        assertEquals(before, h.state.activeMs)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `begin while session open rolls old session`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.Begin("book-b", 3_000L))
        assertEquals(1, h.stats.rolledCount)
        assertEquals(3_000L, h.state.activeMs)
        assertEquals("book-b", h.state.bookId)
        assertEquals(SessionStage.Degraded, h.stage)
    }

    @Test
    fun `end without session returns zero and rejected`() {
        val h = ReadingSessionHost()
        val duration = h.endSession(1_000L)
        assertEquals(0L, duration)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `backwards timestamp is invalid and activeMs never negative`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin(null, 1_000L))
        h.dispatch(SessionEvent.Pause(500L))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.activeMs >= 0L)
    }

    @Test
    fun `negative timestamp enters failed`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", -5L))
        assertEquals(SessionStage.Failed, h.stage)
    }

    @Test
    fun `end clears book id and counters`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.TurnPage)
        h.dispatch(SessionEvent.End(2_000L))
        assertNull(h.state.bookId)
        assertEquals(0, h.state.pagesTurned)
        assertEquals(0L, h.state.activeMs)
    }

    @Test
    fun `resume after pause keeps session alive`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.Pause(1_000L))
        h.dispatch(SessionEvent.Resume(1_000L))
        h.dispatch(SessionEvent.TurnPage)
        assertEquals(1, h.state.pagesTurned)
        assertFalse(h.state.paused)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReadingSessionHost()
        h.dispatch(SessionEvent.Begin("book-a", 0L))
        h.dispatch(SessionEvent.End(1_000L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["rolledCount"])
    }
}
