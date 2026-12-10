package io.legado.app.core.host.audioresume

import io.legado.app.core.host.audioresume.ResumeEvent
import io.legado.app.core.host.audioresume.ResumeMark
import io.legado.app.core.host.audioresume.ResumeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 续听点计算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class AudioresumeHostTest {

    private fun host() = AudioresumeHost()

    private fun load(h: AudioresumeHost, count: Int = 3, length: Long = 1000L) {
        h.dispatch(ResumeEvent.LoadContext(count, length))
    }

    @Test
    fun `initial state empty with zero placeholder point`() {
        val h = host()
        assertEquals(0, h.state.point.chapterIndex)
        assertEquals(0L, h.state.point.offsetMs)
        assertFalse(h.state.point.advanced)
        assertEquals(ResumeStage.Empty, h.stage)
    }

    @Test
    fun `load context lands ready with count and length`() {
        val h = host()
        load(h, count = 3, length = 1000L)
        assertEquals(3, h.state.chapterCount)
        assertEquals(1000L, h.state.chapterLengthMs)
        assertTrue(h.state.loaded)
        assertEquals(ResumeStage.Ready, h.stage)
    }

    @Test
    fun `resume mid chapter keeps position as plain point`() {
        val h = host()
        load(h)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 1, lastPositionMs = 420L, playedMs = 400L))
        assertEquals(1, h.state.point.chapterIndex)
        assertEquals(420L, h.state.point.offsetMs)
        assertFalse(h.state.point.advanced)
        assertEquals(ResumeMark.PLAIN, h.lastMark)
        assertEquals(ResumeStage.Ready, h.stage)
    }

    @Test
    fun `negative position clamps to zero and counts clamped`() {
        val h = host()
        load(h)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 0, lastPositionMs = -50L, playedMs = 0L))
        assertEquals(0L, h.state.point.offsetMs)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ResumeMark.CLAMPED, h.lastMark)
        assertEquals(ResumeStage.Degraded, h.stage)
    }

    @Test
    fun `position beyond chapter length clamps to tail`() {
        val h = host()
        load(h, length = 1000L)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 0, lastPositionMs = 1200L, playedMs = 900L))
        assertEquals(1000L, h.state.point.offsetMs)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `chapter finished by played time advances to next chapter start`() {
        val h = host()
        load(h, count = 3, length = 1000L)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 0, lastPositionMs = 900L, playedMs = 1000L))
        assertEquals(1, h.state.point.chapterIndex)
        assertEquals(0L, h.state.point.offsetMs)
        assertTrue(h.state.point.advanced)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(ResumeMark.ADVANCED, h.lastMark)
    }

    @Test
    fun `chapter finished by last position advances to next chapter start`() {
        val h = host()
        load(h, count = 3, length = 1000L)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 0, lastPositionMs = 1000L, playedMs = 100L))
        assertEquals(1, h.state.point.chapterIndex)
        assertEquals(0L, h.state.point.offsetMs)
        assertTrue(h.state.point.advanced)
    }

    @Test
    fun `last chapter finished does not advance and clamps to tail`() {
        val h = host()
        load(h, count = 2, length = 1000L)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 1, lastPositionMs = 1000L, playedMs = 1000L))
        assertEquals(1, h.state.point.chapterIndex)
        assertEquals(1000L, h.state.point.offsetMs)
        assertFalse(h.state.point.advanced)
    }

    @Test
    fun `chapter index out of range fails and counts invalid`() {
        val h = host()
        load(h, count = 3)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 3, lastPositionMs = 100L, playedMs = 0L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ResumeMark.INVALID, h.lastMark)
        assertEquals(ResumeStage.Failed, h.stage)
    }

    @Test
    fun `negative played time fails and counts invalid`() {
        val h = host()
        load(h)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 0, lastPositionMs = 100L, playedMs = -1L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ResumeStage.Failed, h.stage)
    }

    @Test
    fun `resume before context loaded stays empty`() {
        val h = host()
        h.dispatch(ResumeEvent.Resume(chapterIndex = 0, lastPositionMs = 100L, playedMs = 0L))
        assertEquals(ResumeMark.EMPTY, h.lastMark)
        assertEquals("no-context", h.lastHint)
        assertEquals("resume before context loaded", h.reason)
        assertEquals(ResumeStage.Empty, h.stage)
    }

    @Test
    fun `invalid load context carries reason and hint`() {
        val h = host()
        h.dispatch(ResumeEvent.LoadContext(0, 1000L))
        assertEquals(ResumeStage.Failed, h.stage)
        assertEquals("chapter count must be positive and length must be non-negative", h.reason)
        assertEquals("invalid-context", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage is not overwritten by later valid resume`() {
        val h = host()
        load(h, count = 3)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 3, lastPositionMs = 100L, playedMs = 0L))
        h.dispatch(ResumeEvent.Resume(chapterIndex = 1, lastPositionMs = 420L, playedMs = 400L))
        assertEquals(ResumeStage.Failed, h.stage)
        assertEquals("resume parameters out of range", h.reason)
    }

    @Test
    fun `reset restores empty placeholder point`() {
        val h = host()
        load(h)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 1, lastPositionMs = 420L, playedMs = 400L))
        h.dispatch(ResumeEvent.Reset)
        assertFalse(h.state.loaded)
        assertEquals(0, h.state.point.chapterIndex)
        assertEquals(0L, h.state.point.offsetMs)
        assertFalse(h.state.point.advanced)
        assertEquals(ResumeStage.Empty, h.stage)
    }

    @Test
    fun `snapshot records event total and zero side counts`() {
        val h = host()
        load(h)
        h.dispatch(ResumeEvent.Resume(chapterIndex = 1, lastPositionMs = 420L, playedMs = 400L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["finishedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }
}
