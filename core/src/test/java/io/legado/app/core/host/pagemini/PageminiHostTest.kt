package io.legado.app.core.host.pagemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 迷你进度条状态机单测：断言均为具体值——改坏行为即变红。 */
class PageminiHostTest {

    private fun host() = PageminiHost()

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(MiniStage.Empty, h.stage)
        assertEquals(0, h.state.thumbPos)
        assertTrue(h.state.chapterMarks.isEmpty())
    }

    @Test
    fun `first page maps to zero thumb`() {
        val h = host()
        h.dispatch(MiniEvent.Map(0, 5, listOf(2, 3), 1000L))
        assertEquals(MiniStage.Ready, h.stage)
        assertEquals(0, h.state.thumbPos)
    }

    @Test
    fun `middle page maps to four hundred`() {
        val h = host()
        h.dispatch(MiniEvent.Map(2, 5, listOf(2, 3), 1000L))
        assertEquals(400, h.state.thumbPos)
    }

    @Test
    fun `last page maps to full thousand`() {
        val h = host()
        h.dispatch(MiniEvent.Map(5, 5, listOf(5), 1000L))
        assertEquals(1000, h.state.thumbPos)
    }

    @Test
    fun `negative current clamps to zero and degrades`() {
        val h = host()
        h.dispatch(MiniEvent.Map(-3, 5, listOf(5), 1000L))
        assertEquals(MiniStage.Degraded, h.stage)
        assertEquals(0, h.state.thumbPos)
    }

    @Test
    fun `current above total clamps to full thousand`() {
        val h = host()
        h.dispatch(MiniEvent.Map(9, 5, listOf(5), 1000L))
        assertEquals(MiniStage.Degraded, h.stage)
        assertEquals(1000, h.state.thumbPos)
    }

    @Test
    fun `chapter boundaries map to ascending marks`() {
        val h = host()
        h.dispatch(MiniEvent.Map(2, 5, listOf(2, 3), 1000L))
        assertEquals(2, h.state.chapterCount)
        assertEquals(listOf(400, 1000), h.state.chapterMarks)
    }

    @Test
    fun `single chapter fills one full mark`() {
        val h = host()
        h.dispatch(MiniEvent.Map(1, 5, listOf(5), 1000L))
        assertEquals(1, h.state.chapterCount)
        assertEquals(listOf(1000), h.state.chapterMarks)
    }

    @Test
    fun `zero chapter entry is dropped and degrades`() {
        val h = host()
        h.dispatch(MiniEvent.Map(1, 5, listOf(0, 3), 1000L))
        assertEquals(MiniStage.Degraded, h.stage)
        assertEquals(listOf(600), h.state.chapterMarks)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative chapter entry is dropped`() {
        val h = host()
        h.dispatch(MiniEvent.Map(1, 5, listOf(-2, 3), 1000L))
        assertEquals(MiniStage.Degraded, h.stage)
        assertEquals(listOf(600), h.state.chapterMarks)
    }

    @Test
    fun `zero total lands in empty stage`() {
        val h = host()
        h.dispatch(MiniEvent.Map(0, 0, emptyList(), 1000L))
        assertEquals(MiniStage.Empty, h.stage)
        assertEquals(0, h.state.thumbPos)
    }

    @Test
    fun `negative total rejects as invalid`() {
        val h = host()
        h.dispatch(MiniEvent.Map(1, -4, emptyList(), 1000L))
        assertEquals(MiniStage.Failed, h.stage)
        assertEquals(MiniMark.INVALID, h.lastMark)
    }

    @Test
    fun `fail event lands in failed stage`() {
        val h = host()
        h.dispatch(MiniEvent.Fail("mini-crash"))
        assertEquals(MiniStage.Failed, h.stage)
        assertEquals("mini-crash", h.reason)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(MiniEvent.Map(2, 5, listOf(2, 3), 1000L))
        h.dispatch(MiniEvent.Reset)
        assertEquals(MiniStage.Empty, h.stage)
        assertTrue(h.state.chapterMarks.isEmpty())
    }

    @Test
    fun `snapshot keeps mapped count and mark count`() {
        val h = host()
        h.dispatch(MiniEvent.Map(2, 5, listOf(2, 3), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["marksCount"])
        assertEquals(2, snap["mappedCount"])
    }

    @Test
    fun `clamped hint and plain reason clear`() {
        val clamped = host()
        clamped.dispatch(MiniEvent.Map(-3, 5, listOf(5), 1000L))
        assertEquals(MiniMark.DEGRADED, clamped.lastMark)
        assertEquals("current-clamped", clamped.lastHint)
        assertEquals(1, clamped.stats.clampedCount)
        assertEquals(1, clamped.stats.degradedCount)

        val ready = host()
        ready.dispatch(MiniEvent.Map(2, 5, listOf(2, 3), 1000L))
        assertEquals(MiniMark.PLAIN, ready.lastMark)
        assertEquals("", ready.lastHint)
        assertEquals("", ready.reason)
    }

    @Test
    fun `fail reset clear hint`() {
        val failed = host()
        failed.dispatch(MiniEvent.Fail("mini-crash"))
        assertEquals(MiniMark.FAILED, failed.lastMark)
        assertEquals("mini-failed", failed.lastHint)

        failed.dispatch(MiniEvent.Reset)
        assertEquals(MiniMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)
    }
}
