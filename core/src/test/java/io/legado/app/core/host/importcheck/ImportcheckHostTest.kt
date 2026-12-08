package io.legado.app.core.host.importcheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件校验单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ImportcheckHostTest {

    private fun host() = ImportcheckHost()

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(ImportcheckHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.fileName)
        assertEquals(-1, h.state.latest.firstByte)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `plain txt with printable byte passes`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", 2048L, 0x41, 100L))
        assertEquals(ImportcheckVerdict.PASS, h.state.latest.verdict)
        assertEquals(ImportcheckReason.OK, h.state.latest.reason)
        assertEquals("check.pass", h.state.latest.reasonKey)
        assertFalse(h.state.latest.retryable)
        assertEquals("none", h.state.latest.action)
        assertEquals(ImportcheckHostState.Ready, h.hostState)
    }

    @Test
    fun `epub with utf8 bom lead passes`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("book.epub", 99L, 0xEF, 100L))
        assertEquals(ImportcheckVerdict.PASS, h.state.latest.verdict)
        assertEquals(1, h.stats.passCount)
    }

    @Test
    fun `empty file fails as non retryable`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("empty.txt", 0L, -1, 100L))
        assertEquals(ImportcheckVerdict.FAIL, h.state.latest.verdict)
        assertEquals(ImportcheckReason.EMPTY_FILE, h.state.latest.reason)
        assertFalse(h.state.latest.retryable)
        assertEquals("reselect-file", h.state.latest.action)
        assertEquals(ImportcheckHostState.Failed, h.hostState)
    }

    @Test
    fun `oversized file fails as too large`() {
        val h = host()
        val big = ImportcheckHost.MAX_BYTES + 1L
        h.dispatch(ImportcheckEvent.Check("big.txt", big, 0x61, 100L))
        assertEquals(ImportcheckReason.TOO_LARGE, h.state.latest.reason)
        assertFalse(h.state.latest.retryable)
        assertEquals("compress-or-split", h.state.latest.action)
        assertEquals(ImportcheckHostState.Failed, h.hostState)
    }

    @Test
    fun `unknown extension with text byte warns`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("notes.xyz", 100L, 0x62, 100L))
        assertEquals(ImportcheckVerdict.WARN, h.state.latest.verdict)
        assertEquals(ImportcheckReason.EXT_UNKNOWN, h.state.latest.reason)
        assertEquals("confirm-open", h.state.latest.action)
        assertEquals(ImportcheckHostState.Degraded, h.hostState)
    }

    @Test
    fun `unknown extension with binary byte fails`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("blob.bin", 100L, 0x01, 100L))
        assertEquals(ImportcheckVerdict.FAIL, h.state.latest.verdict)
        assertEquals(ImportcheckReason.EXT_UNKNOWN, h.state.latest.reason)
        assertEquals("reselect-file", h.state.latest.action)
    }

    @Test
    fun `control first byte fails as suspect encoding and retryable`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("odd.txt", 100L, 0x00, 100L))
        assertEquals(ImportcheckReason.SUSPECT_ENCODING, h.state.latest.reason)
        assertTrue(h.state.latest.retryable)
        assertEquals("retry-convert", h.state.latest.action)
        assertEquals(1, h.stats.retryableFailCount)
        assertEquals(ImportcheckHostState.Degraded, h.hostState)
    }

    @Test
    fun `negative byte count counts invalid`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", -5L, 0x41, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ImportcheckReason.INVALID_INPUT, h.state.latest.reason)
    }

    @Test
    fun `first byte out of range counts invalid`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", 10L, 256, 100L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ImportcheckReason.INVALID_INPUT, h.state.latest.reason)
    }

    @Test
    fun `uppercase extension is normalized and passes`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("NOVEL.TXT", 50L, 0x42, 100L))
        assertEquals(ImportcheckVerdict.PASS, h.state.latest.verdict)
    }

    @Test
    fun `known md zip umd docx extensions pass`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.md", 10L, 0x63, 1L))
        h.dispatch(ImportcheckEvent.Check("b.zip", 10L, 0x63, 2L))
        h.dispatch(ImportcheckEvent.Check("c.umd", 10L, 0x63, 3L))
        h.dispatch(ImportcheckEvent.Check("d.docx", 10L, 0x63, 4L))
        assertEquals(4, h.stats.passCount)
    }

    @Test
    fun `fail followed by pass keeps degraded because history had fail`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("empty.txt", 0L, -1, 100L))
        h.dispatch(ImportcheckEvent.Check("good.txt", 30L, 0x64, 200L))
        assertEquals(ImportcheckVerdict.PASS, h.state.latest.verdict)
        assertEquals(ImportcheckHostState.Degraded, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", 10L, 0x61, 100L))
        h.dispatch(ImportcheckEvent.Check("empty.txt", 0L, -1, 200L))
        h.dispatch(ImportcheckEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.failCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", 10L, 0x61, 100L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["passCount"])
        assertEquals(0, snap["warnCount"])
        assertEquals(0, snap["failCount"])
        assertEquals(0, snap["retryableFailCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `history accumulates every check`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", 10L, 0x61, 1L))
        h.dispatch(ImportcheckEvent.Check("b.txt", 10L, 0x62, 2L))
        assertEquals(2, h.state.history.size)
        assertEquals(10L, h.state.history[0].byteCount)
    }

    @Test
    fun `lastMark follows latest verdict`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", 10L, 0x41, 1L))
        assertEquals(ImportcheckMark.ACCEPTED, h.lastMark)
        h.dispatch(ImportcheckEvent.Check("blob.bin", 100L, 0x01, 2L))
        assertEquals(ImportcheckMark.FAIL, h.lastMark)
        h.dispatch(ImportcheckEvent.Check("notes.xyz", 100L, 0x62, 3L))
        assertEquals(ImportcheckMark.WARN, h.lastMark)
    }

    @Test
    fun `invalid input reports failed and carries reason hint`() {
        val h = host()
        h.dispatch(ImportcheckEvent.Check("a.txt", -5L, 0x41, 100L))
        assertEquals(ImportcheckHostState.Failed, h.hostState)
        assertEquals("check.input.negative-bytes", h.lastHint)
        assertEquals(ImportcheckMark.FAIL, h.lastMark)
    }
}
