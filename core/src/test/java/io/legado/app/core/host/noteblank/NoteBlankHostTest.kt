package io.legado.app.core.host.noteblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class NoteBlankHostTest {

    private fun newHost(): NoteBlankHost = NoteBlankHost()

    private fun present(
        h: NoteBlankHost,
        cause: BlankCause,
        hasFilter: Boolean = false,
        nowMs: Long = 1000L,
    ) {
        h.dispatch(BlankEvent.Present(cause = cause, hasFilter = hasFilter, nowMs = nowMs))
    }

    private fun face(h: NoteBlankHost): BlankFace = when (val s = h.state) {
        is BlankState.Ready -> s.face
        is BlankState.Degraded -> s.face
        is BlankState.Empty -> BlankFace(BlankCause.NO_NOTES, "", "", false)
        is BlankState.Failed -> BlankFace(BlankCause.LOAD_FAILED, "", "", false)
    }

    @Test
    fun `no notes copy key`() {
        val h = newHost()
        present(h, BlankCause.NO_NOTES)
        assertEquals(NoteBlankHost.KEY_NO_NOTES, face(h).copyKey)
    }

    @Test
    fun `no notes suggestion text`() {
        val h = newHost()
        present(h, BlankCause.NO_NOTES)
        assertEquals(NoteBlankHost.SUG_NO_NOTES, face(h).suggestion)
    }

    @Test
    fun `no notes suggestion disabled`() {
        val h = newHost()
        present(h, BlankCause.NO_NOTES)
        assertFalse(face(h).suggestionEnabled)
    }

    @Test
    fun `no result copy key`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = true)
        assertEquals(NoteBlankHost.KEY_NO_RESULT, face(h).copyKey)
    }

    @Test
    fun `no result suggestion enabled`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = true)
        assertTrue(face(h).suggestionEnabled)
        assertEquals(NoteBlankHost.SUG_NO_RESULT, face(h).suggestion)
    }

    @Test
    fun `load failed copy key`() {
        val h = newHost()
        present(h, BlankCause.LOAD_FAILED)
        assertEquals(NoteBlankHost.KEY_LOAD_FAILED, face(h).copyKey)
    }

    @Test
    fun `load failed suggestion disabled`() {
        val h = newHost()
        present(h, BlankCause.LOAD_FAILED)
        assertFalse(face(h).suggestionEnabled)
        assertEquals(NoteBlankHost.SUG_LOAD_FAILED, face(h).suggestion)
    }

    @Test
    fun `no result without filter is Degraded`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = false)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.inconsistentCount)
        val degraded = h.state as BlankState.Degraded
        assertEquals(NoteBlankHost.ISSUE_INCONSISTENT, degraded.issue)
    }

    @Test
    fun `no result with filter is Ready`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = true)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `data missing yields Failed with reason`() {
        val h = newHost()
        h.dispatch(BlankEvent.DataMissing("批注源断了"))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("批注源断了", h.reason)
    }

    @Test
    fun `initial state is Empty`() {
        val h = newHost()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(NoteBlankHost.REASON_EMPTY, h.reason)
    }

    @Test
    fun `reset yields Empty and clears action`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = true)
        h.dispatch(BlankEvent.ClearFilters)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.pendingAction)
    }

    @Test
    fun `clear filters registers pending action and counts`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = true)
        h.dispatch(BlankEvent.ClearFilters)
        assertEquals(NoteBlankHost.ACTION_CLEAR_FILTERS, h.pendingAction)
        assertEquals(1, h.stats.actionCount)
    }

    @Test
    fun `present under Failed stage marked invalid`() {
        val h = newHost()
        h.dispatch(BlankEvent.DataMissing("断了"))
        present(h, BlankCause.NO_NOTES)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `now ms recorded from present event`() {
        val h = newHost()
        present(h, BlankCause.NO_NOTES, nowMs = 5555555555L)
        assertEquals(5555555555L, h.lastNowMs)
    }

    @Test
    fun `stats snapshot baseline all zero`() {
        val snap = NoteBlankStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
        val h = newHost()
        present(h, BlankCause.NO_NOTES)
        assertEquals(1, h.stats.snapshot()["eventTotal"])
    }

    @Test
    fun `snapshot six keys and always zero counters`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = false)
        assertEquals(6, h.stats.snapshot().size)
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0, h.stats.missingChapterCount)
    }

    @Test
    fun `clear filters under failed marked invalid`() {
        val h = newHost()
        h.dispatch(BlankEvent.DataMissing("断了"))
        h.dispatch(BlankEvent.ClearFilters)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("", h.pendingAction)
    }

    @Test
    fun `reset keeps inconsistent ledger`() {
        val h = newHost()
        present(h, BlankCause.NO_RESULT, hasFilter = false)
        h.dispatch(BlankEvent.Reset)
        assertEquals(1, h.stats.inconsistentCount)
    }
}
