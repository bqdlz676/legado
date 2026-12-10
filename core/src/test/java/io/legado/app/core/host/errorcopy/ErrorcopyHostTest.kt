package io.legado.app.core.host.errorcopy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 错误文案单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ErrorcopyHostTest {

    private fun host() = ErrorcopyHost()

    @Test
    fun `initial state is empty with placeholder bundle`() {
        val h = host()
        assertEquals(ErrorcopyHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.titleKey)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `network first attempt gives first body key without switch suggestion`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 100L))
        assertEquals("copy.net.title", h.state.latest.titleKey)
        assertEquals("copy.net.body.first", h.state.latest.bodyKey)
        assertFalse(h.state.latest.switchSource)
        assertEquals(ErrorcopyHostState.Degraded, h.hostState)
        assertEquals(1, h.stats.firstCount)
    }

    @Test
    fun `source rule first attempt gives rule namespace keys`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.SOURCE_RULE, 1, 100L))
        assertEquals("copy.rule.title", h.state.latest.titleKey)
        assertEquals("copy.rule.body.first", h.state.latest.bodyKey)
    }

    @Test
    fun `parse second attempt gives retry body key`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.PARSE, 2, 100L))
        assertEquals("copy.parse.title", h.state.latest.titleKey)
        assertEquals("copy.parse.body.retry", h.state.latest.bodyKey)
        assertFalse(h.state.latest.switchSource)
        assertEquals(1, h.stats.secondCount)
    }

    @Test
    fun `file third attempt gives giveup body and switch suggestion`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.FILE, 3, 100L))
        assertEquals("copy.file.title", h.state.latest.titleKey)
        assertEquals("copy.file.body.giveup", h.state.latest.bodyKey)
        assertTrue(h.state.latest.switchSource)
        assertEquals(ErrorcopyHostState.Failed, h.hostState)
        assertEquals(1, h.stats.switchSourceCount)
    }

    @Test
    fun `unknown third attempt also suggests switch source`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.UNKNOWN, 3, 100L))
        assertEquals("copy.unknown.body.giveup", h.state.latest.bodyKey)
        assertTrue(h.state.latest.switchSource)
    }

    @Test
    fun `fourth attempt still belongs to later bucket and switches`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 4, 100L))
        assertTrue(h.state.latest.switchSource)
        assertEquals(1, h.stats.laterCount)
        assertEquals("copy.net.body.giveup", h.state.latest.bodyKey)
    }

    @Test
    fun `zero attempt falls back to invalid body without switch suggestion`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.PARSE, 0, 100L))
        assertEquals("copy.invalid.body", h.state.latest.bodyKey)
        assertFalse(h.state.latest.switchSource)
        assertEquals(1, h.stats.invalidAttemptCount)
        assertEquals(0, h.state.latest.attempt)
    }

    @Test
    fun `negative attempt is counted invalid`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.FILE, -3, 100L))
        assertEquals("copy.invalid.body", h.state.latest.bodyKey)
        assertEquals(1, h.stats.invalidAttemptCount)
        assertEquals(-3, h.state.latest.attempt)
    }

    @Test
    fun `third attempt body key uses giveup suffix`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.SOURCE_RULE, 3, 100L))
        assertEquals("copy.rule.body.giveup", h.state.latest.bodyKey)
    }

    @Test
    fun `consecutive same kind and attempt counts repeat`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 1L))
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 2L))
        assertEquals(1, h.stats.repeatCount)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `dismiss moves host to ready but keeps history`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.PARSE, 1, 100L))
        h.dispatch(ErrorcopyEvent.Dismiss)
        assertEquals(ErrorcopyHostState.Ready, h.hostState)
        assertEquals(1, h.stats.dismissedCount)
        assertEquals(1, h.state.history.size)
    }

    @Test
    fun `dismiss with empty history is rejected`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ErrorcopyHostState.Empty, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 1L))
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.FILE, 3, 2L))
        h.dispatch(ErrorcopyEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(2, h.stats.composedTotal)
        assertEquals(1, h.stats.firstCount)
        assertEquals(1, h.stats.laterCount)
    }

    @Test
    fun `attempt buckets split by retry count`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 1L))
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.PARSE, 2, 2L))
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.FILE, 3, 3L))
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.UNKNOWN, 5, 4L))
        assertEquals(1, h.stats.firstCount)
        assertEquals(1, h.stats.secondCount)
        assertEquals(2, h.stats.laterCount)
        assertEquals(2, h.stats.switchSourceCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["composedTotal"])
        assertEquals(1, snap["firstCount"])
        assertEquals(0, snap["secondCount"])
        assertEquals(0, snap["laterCount"])
        assertEquals(0, snap["switchSourceCount"])
        assertEquals(0, snap["invalidAttemptCount"])
        assertEquals(0, snap["repeatCount"])
        assertEquals(0, snap["dismissedCount"])
    }

    @Test
    fun `bundle keeps kind and timestamp`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.SOURCE_RULE, 2, 777L))
        assertEquals(CopyKind.SOURCE_RULE, h.state.latest.kind)
        assertEquals(777L, h.state.latest.atMs)
    }

    @Test
    fun `同类别不同次数不计重复`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 1, 1L))
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.NETWORK, 2, 2L))
        assertEquals(0, h.stats.repeatCount)
        assertEquals(2, h.stats.composedTotal)
    }

    @Test
    fun `复位后忽略被拒且快照键集合完整`() {
        val h = host()
        h.dispatch(ErrorcopyEvent.Compose(CopyKind.PARSE, 1, 1L))
        h.dispatch(ErrorcopyEvent.Reset)
        h.dispatch(ErrorcopyEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ErrorcopyHostState.Empty, h.hostState)
        assertEquals("nothing-to-dismiss", h.lastHint)
        assertEquals(8, h.stats.snapshot().size)
    }
}
