package io.legado.app.core.host.errorblanky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ErrorblankyHostTest {

    private fun host() = ErrorblankyHost()

    @Test
    fun `initial state is empty with placeholder record`() {
        val h = host()
        assertEquals(ErrorblankyHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.titleKey)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `missing code falls back to missing code copy and report suggestion`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "boom", 100L))
        assertEquals(BlankCase.MISSING_CODE, h.state.latest.case)
        assertEquals("blank.code.missing.title", h.state.latest.titleKey)
        assertEquals("blank.code.missing.body", h.state.latest.bodyKey)
        assertEquals("report-code", h.state.latest.reportSuggestion)
        assertEquals(ErrorblankyHostState.Failed, h.hostState)
        assertEquals(1, h.stats.missingCodeCount)
    }

    @Test
    fun `empty message falls back to empty message copy and report suggestion`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "NET_TIMEOUT", "", 100L))
        assertEquals(BlankCase.EMPTY_MESSAGE, h.state.latest.case)
        assertEquals("blank.message.empty.title", h.state.latest.titleKey)
        assertEquals("blank.message.empty.body", h.state.latest.bodyKey)
        assertEquals("report-message", h.state.latest.reportSuggestion)
        assertEquals(ErrorblankyHostState.Degraded, h.hostState)
    }

    @Test
    fun `unclassified falls back to unclassified copy and stack report`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(false, "X_9", "weird", 100L))
        assertEquals(BlankCase.UNCLASSIFIED, h.state.latest.case)
        assertEquals("blank.unclassified.title", h.state.latest.titleKey)
        assertEquals("blank.unclassified.body", h.state.latest.bodyKey)
        assertEquals("report-stack", h.state.latest.reportSuggestion)
        assertEquals(ErrorblankyHostState.Failed, h.hostState)
    }

    @Test
    fun `known kind with full info passes through`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "NET_TIMEOUT", "slow", 100L))
        assertEquals(BlankCase.PASS, h.state.latest.case)
        assertEquals("blank.pass.title", h.state.latest.titleKey)
        assertEquals("blank.pass.body", h.state.latest.bodyKey)
        assertEquals("none", h.state.latest.reportSuggestion)
        assertEquals(ErrorblankyHostState.Degraded, h.hostState)
        assertEquals(1, h.stats.passCount)
    }

    @Test
    fun `missing code takes priority over empty message`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(false, "", "", 100L))
        assertEquals(BlankCase.MISSING_CODE, h.state.latest.case)
        assertEquals("report-code", h.state.latest.reportSuggestion)
    }

    @Test
    fun `whitespace only code counts as missing`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "   ", "boom", 100L))
        assertEquals(BlankCase.MISSING_CODE, h.state.latest.case)
    }

    @Test
    fun `whitespace only message counts as empty`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "FILE_X", "  ", 100L))
        assertEquals(BlankCase.EMPTY_MESSAGE, h.state.latest.case)
    }

    @Test
    fun `missing code wins even when kind unknown`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(false, "", "boom", 100L))
        assertEquals(BlankCase.MISSING_CODE, h.state.latest.case)
    }

    @Test
    fun `report count excludes pass through`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "boom", 1L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "", 2L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "msg", 3L))
        assertEquals(2, h.stats.reportCount)
        assertEquals(1, h.stats.passCount)
    }

    @Test
    fun `dismiss moves host to ready but keeps history`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(false, "X", "weird", 100L))
        h.dispatch(ErrorblankyEvent.Dismiss)
        assertEquals(ErrorblankyHostState.Ready, h.hostState)
        assertEquals(1, h.stats.dismissedCount)
        assertEquals(1, h.state.history.size)
    }

    @Test
    fun `dismiss with empty history is rejected`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ErrorblankyHostState.Empty, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "a", 1L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "b", 2L))
        h.dispatch(ErrorblankyEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(2, h.stats.assembledTotal)
        assertEquals(1, h.stats.missingCodeCount)
        assertEquals(1, h.stats.passCount)
    }

    @Test
    fun `case counts split by verdict`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "a", 1L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "", 2L))
        h.dispatch(ErrorblankyEvent.Assemble(false, "C", "d", 3L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "e", 4L))
        assertEquals(1, h.stats.missingCodeCount)
        assertEquals(1, h.stats.emptyMessageCount)
        assertEquals(1, h.stats.unclassifiedCount)
        assertEquals(1, h.stats.passCount)
        assertEquals(3, h.stats.reportCount)
    }

    @Test
    fun `consecutive same case counts repeat`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "a", 1L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "b", 2L))
        assertEquals(1, h.stats.repeatCount)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "a", 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["assembledTotal"])
        assertEquals(0, snap["unclassifiedCount"])
        assertEquals(1, snap["missingCodeCount"])
        assertEquals(0, snap["emptyMessageCount"])
        assertEquals(0, snap["passCount"])
        assertEquals(1, snap["reportCount"])
        assertEquals(0, snap["repeatCount"])
        assertEquals(0, snap["dismissedCount"])
    }

    @Test
    fun `record keeps timestamp`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "msg", 777L))
        assertEquals(777L, h.state.latest.atMs)
    }

    @Test
    fun `非相邻同情形不计入重复`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "a", 1L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "C", "  ", 2L))
        h.dispatch(ErrorblankyEvent.Assemble(true, "", "c", 3L))
        assertEquals(3, h.stats.assembledTotal)
        assertEquals(0, h.stats.repeatCount)
    }

    @Test
    fun `复位后忽略被拒回到空态`() {
        val h = host()
        h.dispatch(ErrorblankyEvent.Assemble(false, "X", "weird", 100L))
        h.dispatch(ErrorblankyEvent.Reset)
        h.dispatch(ErrorblankyEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ErrorblankyHostState.Empty, h.hostState)
        assertEquals("nothing-to-dismiss", h.lastHint)
    }
}
