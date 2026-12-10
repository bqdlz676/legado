package io.legado.app.core.host.bmkblank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态评估单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Bmkblank2HostTest {

    private fun host() = Bmkblank2Host()

    private fun assess(
        h: Bmkblank2Host,
        bookmarks: Int,
        lines: Int,
        good: Int,
        bad: Int,
        nowMs: Long,
    ) {
        h.dispatch(Bmkblank2Event.Assess(bookmarks, lines, good, bad, nowMs))
    }

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(Bmkblank2HostState.Empty, h.hostState)
        assertEquals(Bmkblank2Scene.NONE, h.state.latest.scene)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `normal content resolves none and ready`() {
        val h = host()
        assess(h, 3, 3, 3, 0, 100L)
        assertEquals(Bmkblank2Scene.NONE, h.state.latest.scene)
        assertEquals(Bmkblank2HostState.Ready, h.hostState)
        assertEquals("blank.content.ok", h.state.latest.advice.copyKey)
        assertEquals("none", h.state.latest.advice.suggestion)
        assertEquals(0, h.state.latest.advice.severity)
        assertFalse(h.state.latest.advice.retryable)
    }

    @Test
    fun `no bookmarks resolves empty state`() {
        val h = host()
        assess(h, 0, 0, 0, 0, 200L)
        assertEquals(Bmkblank2Scene.NO_BOOKMARKS, h.state.latest.scene)
        assertEquals(Bmkblank2HostState.Empty, h.hostState)
        assertEquals("blank.bookmark.none", h.state.latest.advice.copyKey)
        assertEquals("open-shelf-and-add", h.state.latest.advice.suggestion)
        assertFalse(h.state.latest.advice.retryable)
    }

    @Test
    fun `empty text resolves empty state with retryable advice`() {
        val h = host()
        assess(h, 3, 0, 0, 0, 300L)
        assertEquals(Bmkblank2Scene.EMPTY_TEXT, h.state.latest.scene)
        assertEquals(Bmkblank2HostState.Empty, h.hostState)
        assertEquals("blank.import.empty", h.state.latest.advice.copyKey)
        assertEquals("paste-exported-text", h.state.latest.advice.suggestion)
        assertEquals(2, h.state.latest.advice.severity)
        assertTrue(h.state.latest.advice.retryable)
    }

    @Test
    fun `all bad lines resolves failed state`() {
        val h = host()
        assess(h, 3, 3, 0, 3, 400L)
        assertEquals(Bmkblank2Scene.ALL_BAD_LINES, h.state.latest.scene)
        assertEquals(Bmkblank2HostState.Failed, h.hostState)
        assertEquals("blank.import.all-bad", h.state.latest.advice.copyKey)
        assertEquals("check-encoding-and-format", h.state.latest.advice.suggestion)
        assertEquals(3, h.state.latest.advice.severity)
        assertTrue(h.state.latest.advice.retryable)
    }

    @Test
    fun `mixed good and bad content degrades`() {
        val h = host()
        assess(h, 3, 3, 2, 1, 500L)
        assertEquals(Bmkblank2Scene.NONE, h.state.latest.scene)
        assertEquals(Bmkblank2HostState.Degraded, h.hostState)
    }

    @Test
    fun `negative count lands in failed state as invalid input`() {
        val h = host()
        assess(h, -1, 0, 0, 0, 600L)
        assertEquals(Bmkblank2HostState.Failed, h.hostState)
        assertEquals("blank.input.invalid", h.state.latest.advice.copyKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `no bookmark scene increments its stat counter`() {
        val h = host()
        assess(h, 0, 0, 0, 0, 800L)
        assertEquals(1, h.stats.noBookmarkCount)
        assertEquals(0, h.stats.emptyTextCount)
        assertEquals(0, h.stats.allBadCount)
    }

    @Test
    fun `empty text scene increments its stat counter`() {
        val h = host()
        assess(h, 3, 0, 0, 0, 900L)
        assertEquals(1, h.stats.emptyTextCount)
        assertEquals(0, h.stats.noBookmarkCount)
    }

    @Test
    fun `all bad scene increments its stat counter`() {
        val h = host()
        assess(h, 3, 3, 0, 3, 1000L)
        assertEquals(1, h.stats.allBadCount)
        assertEquals(0, h.stats.noneCount)
    }

    @Test
    fun `no bookmark takes priority over empty text`() {
        val h = host()
        assess(h, 0, 0, 0, 0, 1100L)
        assertEquals(Bmkblank2Scene.NO_BOOKMARKS, h.state.latest.scene)
    }

    @Test
    fun `zero good and zero bad with non empty text is not all bad`() {
        val h = host()
        assess(h, 3, 3, 0, 0, 1200L)
        assertEquals(Bmkblank2Scene.NONE, h.state.latest.scene)
        assertEquals(Bmkblank2HostState.Ready, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        assess(h, 3, 3, 3, 0, 1300L)
        assess(h, 3, 3, 0, 3, 1400L)
        h.dispatch(Bmkblank2Event.Reset)
        assertTrue(h.state.history.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.allBadCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        assess(h, 3, 3, 3, 0, 1500L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["noneCount"])
        assertEquals(0, snap["noBookmarkCount"])
        assertEquals(0, snap["emptyTextCount"])
        assertEquals(0, snap["allBadCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["resetCount"])
    }

}
