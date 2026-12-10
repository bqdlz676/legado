package io.legado.app.core.host.importstage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入阶段机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ImportstageHostTest {

    private fun host() = ImportstageHost()

    private fun happyPath(h: ImportstageHost) {
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("novel.txt", 4096L, 1000L))
        h.dispatch(ImportstageEvent.ValidatePassed(1100L))
        h.dispatch(ImportstageEvent.ParseAccepted(12, 1200L))
        h.dispatch(ImportstageEvent.PersistAccepted("book-001", 1300L))
    }

    @Test
    fun `initial state is empty idle with blank fields`() {
        val h = host()
        assertEquals(ImportstageHostState.Empty, h.hostState)
        assertEquals(ImportstageStage.IDLE, h.state.stage)
        assertEquals("", h.state.fileName)
        assertEquals(0L, h.state.bytes)
        assertEquals(0, h.state.chapterCount)
        assertEquals("", h.state.bookKey)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `begin select moves to select and becomes ready`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        assertEquals(ImportstageStage.SELECT, h.state.stage)
        assertEquals(ImportstageHostState.Ready, h.hostState)
        assertEquals(1, h.stats.acceptedCount)
    }

    @Test
    fun `happy path reaches done with stored fields`() {
        val h = host()
        happyPath(h)
        assertEquals(ImportstageStage.DONE, h.state.stage)
        assertEquals("novel.txt", h.state.fileName)
        assertEquals(4096L, h.state.bytes)
        assertEquals(12, h.state.chapterCount)
        assertEquals("book-001", h.state.bookKey)
        assertEquals(5, h.state.history.size)
    }

    @Test
    fun `select accepted stores file name and bytes`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("long.epub", 8192L, 100L))
        assertEquals("long.epub", h.state.fileName)
        assertEquals(8192L, h.state.bytes)
        assertEquals(ImportstageStage.VALIDATE, h.state.stage)
    }

    @Test
    fun `validate passed from wrong stage is rejected`() {
        val h = host()
        h.dispatch(ImportstageEvent.ValidatePassed(100L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ImportstageStage.IDLE, h.state.stage)
    }

    @Test
    fun `retryable fail keeps stage and retry returns to it`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", 10L, 100L))
        h.dispatch(ImportstageEvent.StageFail(ImportstageStage.VALIDATE, true, "check-busy", 200L))
        assertEquals(ImportstageHostState.Degraded, h.hostState)
        assertTrue(h.state.failRetryable)
        assertEquals(1, h.stats.retryableFailCount)
        h.dispatch(ImportstageEvent.Retry(300L))
        assertEquals(ImportstageStage.VALIDATE, h.state.stage)
        assertEquals(1, h.stats.retryCount)
        assertEquals(ImportstageVerdict.PASS, h.state.lastVerdict)
    }

    @Test
    fun `fatal fail lands failed host state`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", 10L, 100L))
        h.dispatch(ImportstageEvent.StageFail(ImportstageStage.VALIDATE, false, "corrupt", 200L))
        assertEquals(ImportstageHostState.Failed, h.hostState)
        assertEquals(1, h.stats.fatalFailCount)
        assertEquals("corrupt", h.state.failReasonCode)
        assertFalse(h.state.failRetryable)
    }

    @Test
    fun `retry without pending failure is rejected`() {
        val h = host()
        h.dispatch(ImportstageEvent.Retry(100L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.retryCount)
    }

    @Test
    fun `blank file name counts invalid`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("   ", 10L, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("", h.state.fileName)
    }

    @Test
    fun `negative bytes counts invalid`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", -1L, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0L, h.state.bytes)
    }

    @Test
    fun `negative chapter count counts invalid`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", 10L, 100L))
        h.dispatch(ImportstageEvent.ValidatePassed(110L))
        h.dispatch(ImportstageEvent.ParseAccepted(-3, 120L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.chapterCount)
    }

    @Test
    fun `blank book key counts invalid`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", 10L, 100L))
        h.dispatch(ImportstageEvent.ValidatePassed(110L))
        h.dispatch(ImportstageEvent.ParseAccepted(2, 120L))
        h.dispatch(ImportstageEvent.PersistAccepted("  ", 130L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("", h.state.bookKey)
    }

    @Test
    fun `stage fail on mismatched stage is rejected`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.StageFail(ImportstageStage.PARSE, false, "x", 100L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.fatalFailCount)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = host()
        happyPath(h)
        h.dispatch(ImportstageEvent.Reset)
        assertEquals(ImportstageStage.IDLE, h.state.stage)
        assertEquals("", h.state.fileName)
        assertTrue(h.state.history.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(5, h.stats.acceptedCount)
    }

    @Test
    fun `history size matches accepted transitions and fail records`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", 10L, 100L))
        h.dispatch(ImportstageEvent.StageFail(ImportstageStage.VALIDATE, false, "bad", 110L))
        assertEquals(3, h.state.history.size)
        assertEquals(2, h.stats.acceptedCount)
    }

    @Test
    fun `blank reason code counts invalid`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.StageFail(ImportstageStage.SELECT, true, "", 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.stats.retryableFailCount)
    }

    @Test
    fun `persist accepted from wrong stage is rejected`() {
        val h = host()
        h.dispatch(ImportstageEvent.PersistAccepted("key", 100L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("", h.state.bookKey)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        happyPath(h)
        val snap = h.stats.snapshot()
        assertEquals(5, snap["eventTotal"])
        assertEquals(5, snap["acceptedCount"])
        assertEquals(0, snap["retryableFailCount"])
        assertEquals(0, snap["fatalFailCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["retryCount"])
    }

    @Test
    fun `mark and hint after accepted and retry`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        assertEquals(ImportstageMark.ACCEPTED, h.lastMark)
        assertEquals("selecting", h.lastHint)
        h.dispatch(ImportstageEvent.SelectAccepted("a.txt", 10L, 100L))
        h.dispatch(ImportstageEvent.StageFail(ImportstageStage.VALIDATE, true, "busy", 200L))
        h.dispatch(ImportstageEvent.Retry(300L))
        assertEquals(ImportstageMark.RETRIED, h.lastMark)
        assertEquals("retried", h.lastHint)
    }

    @Test
    fun `second begin select is rejected`() {
        val h = host()
        h.dispatch(ImportstageEvent.BeginSelect())
        h.dispatch(ImportstageEvent.BeginSelect())
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ImportstageMark.REJECTED, h.lastMark)
        assertEquals("begin-select-not-idle", h.lastHint)
    }
}
