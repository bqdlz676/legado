package io.legado.app.core.host.importfail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 失败归因单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ImportfailHostTest {

    private fun host() = ImportfailHost()

    @Test
    fun `initial state is empty with placeholder record`() {
        val h = host()
        assertEquals(ImportfailHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.code)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `net timeout maps to retryable network fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "slow", 100L))
        assertEquals(FailCategory.NETWORK, h.state.latest.category)
        assertEquals("fail.network.timeout", h.state.latest.reasonKey)
        assertTrue(h.state.latest.retryable)
        assertEquals("retry-download", h.state.latest.action)
        assertEquals(ImportfailHostState.Degraded, h.hostState)
    }

    @Test
    fun `net offline maps to retryable network fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_OFFLINE", "airplane", 100L))
        assertTrue(h.state.latest.retryable)
        assertEquals("check-network", h.state.latest.action)
        assertEquals(1, h.stats.retryableCount)
    }

    @Test
    fun `truncated file maps to retryable file fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("FILE_TRUNCATED", "tail-missing", 100L))
        assertEquals(FailCategory.FILE_CORRUPT, h.state.latest.category)
        assertTrue(h.state.latest.retryable)
        assertEquals("reselect-file", h.state.latest.action)
    }

    @Test
    fun `corrupt file maps to fatal file fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("FILE_CORRUPT", "bad-checksum", 100L))
        assertFalse(h.state.latest.retryable)
        assertEquals("re-export-source", h.state.latest.action)
        assertEquals(ImportfailHostState.Failed, h.hostState)
        assertEquals(1, h.stats.fatalCount)
    }

    @Test
    fun `encoding guess failure maps to fatal encoding fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("ENC_GUESS_FAIL", "mix", 100L))
        assertEquals(FailCategory.ENCODING, h.state.latest.category)
        assertFalse(h.state.latest.retryable)
        assertEquals("manual-convert", h.state.latest.action)
    }

    @Test
    fun `permission denied maps to fatal permission fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("PERMISSION_DENIED", "readonly", 100L))
        assertEquals(FailCategory.PERMISSION, h.state.latest.category)
        assertEquals("grant-access", h.state.latest.action)
        assertEquals(ImportfailHostState.Failed, h.hostState)
    }

    @Test
    fun `schema mismatch maps to fatal schema fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("SCHEMA_MISMATCH", "old-format", 100L))
        assertEquals(FailCategory.SCHEMA, h.state.latest.category)
        assertEquals("upgrade-app", h.state.latest.action)
    }

    @Test
    fun `disk full maps to fatal capacity fault`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("DISK_FULL", "no-space", 100L))
        assertEquals(FailCategory.CAPACITY, h.state.latest.category)
        assertEquals("free-space", h.state.latest.action)
    }

    @Test
    fun `unknown code falls back to unknown category`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("WEREWOLF", "?", 100L))
        assertEquals(FailCategory.UNKNOWN, h.state.latest.category)
        assertEquals("fail.unknown", h.state.latest.reasonKey)
        assertEquals("manual-review", h.state.latest.action)
        assertEquals(1, h.stats.unknownCodeCount)
        assertEquals(ImportfailHostState.Failed, h.hostState)
    }

    @Test
    fun `consecutive same code counts repeat`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "a", 1L))
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "b", 2L))
        assertEquals(1, h.stats.repeatCount)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `dismiss moves host to ready but keeps history`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("FILE_CORRUPT", "x", 100L))
        h.dispatch(ImportfailEvent.Dismiss)
        assertEquals(ImportfailHostState.Ready, h.hostState)
        assertEquals(1, h.stats.dismissedCount)
        assertEquals(1, h.state.history.size)
    }

    @Test
    fun `dismiss with empty history is rejected`() {
        val h = host()
        h.dispatch(ImportfailEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ImportfailHostState.Empty, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "a", 1L))
        h.dispatch(ImportfailEvent.Attribute("DISK_FULL", "b", 2L))
        h.dispatch(ImportfailEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(2, h.stats.attributedTotal)
        assertEquals(1, h.stats.retryableCount)
        assertEquals(1, h.stats.fatalCount)
    }

    @Test
    fun `retryable and fatal counts split by verdict`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_OFFLINE", "a", 1L))
        h.dispatch(ImportfailEvent.Attribute("FILE_TRUNCATED", "b", 2L))
        h.dispatch(ImportfailEvent.Attribute("SCHEMA_MISMATCH", "c", 3L))
        assertEquals(2, h.stats.retryableCount)
        assertEquals(1, h.stats.fatalCount)
        assertEquals(3, h.stats.attributedTotal)
    }

    @Test
    fun `new attribute after dismiss leaves degraded again`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "a", 1L))
        h.dispatch(ImportfailEvent.Dismiss)
        h.dispatch(ImportfailEvent.Attribute("NET_OFFLINE", "b", 2L))
        assertEquals(ImportfailHostState.Degraded, h.hostState)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "a", 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["attributedTotal"])
        assertEquals(1, snap["retryableCount"])
        assertEquals(0, snap["fatalCount"])
        assertEquals(0, snap["unknownCodeCount"])
        assertEquals(0, snap["repeatCount"])
        assertEquals(0, snap["dismissedCount"])
    }

    @Test
    fun `record keeps detail and timestamp`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("DISK_FULL", "sd-card", 777L))
        assertEquals("sd-card", h.state.latest.detail)
        assertEquals(777L, h.state.latest.atMs)
    }

    @Test
    fun `mark and hint after attribute then dismiss`() {
        val h = host()
        h.dispatch(ImportfailEvent.Attribute("NET_TIMEOUT", "a", 1L))
        assertEquals(ImportfailMark.ATTRIBUTED, h.lastMark)
        assertEquals("fail.network.timeout", h.lastHint)
        h.dispatch(ImportfailEvent.Dismiss)
        assertEquals(ImportfailMark.DISMISSED, h.lastMark)
        assertEquals("dismissed", h.lastHint)
    }

    @Test
    fun `dismiss empty history rejects with hint`() {
        val h = host()
        h.dispatch(ImportfailEvent.Dismiss)
        assertEquals(ImportfailMark.REJECTED, h.lastMark)
        assertEquals("nothing-to-dismiss", h.lastHint)
    }
}
