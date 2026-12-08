package io.legado.app.core.host.crackfill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冰裂纹填釉单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CrackfillHostTest {

    @Test
    fun `fresh host starts empty with zero fill snapshot`() {
        val h = CrackfillHost()
        assertEquals(CrackfillStage.Empty, h.stage)
        assertEquals(0, h.state.glazeAmount)
        assertEquals(0, h.state.crackLength)
        assertEquals(0, h.state.coveragePerMille)
        assertFalse(h.state.filled)
        assertFalse(h.state.overfilled)
        assertEquals(0, h.state.suggestedAmount)
    }

    @Test
    fun `ready fill above nine eighty is filled`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(99, 100, 1000L))
        assertEquals(CrackfillStage.Ready, h.stage)
        assertEquals(990, h.state.coveragePerMille)
        assertTrue(h.state.filled)
        assertFalse(h.state.overfilled)
        assertEquals(0, h.state.suggestedAmount)
        assertEquals(1, h.stats.successCount)
        assertEquals(CrackfillMark.PLAIN, h.lastMark)
    }

    @Test
    fun `partial fill below full suggests supplement`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(60, 100, 1000L))
        assertEquals(600, h.state.coveragePerMille)
        assertFalse(h.state.filled)
        assertEquals(38, h.state.suggestedAmount)
        assertEquals(CrackfillStage.Ready, h.stage)
    }

    @Test
    fun `thin glaze degrades as underfilled`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(30, 100, 1000L))
        assertEquals(300, h.state.coveragePerMille)
        assertEquals(68, h.state.suggestedAmount)
        assertEquals(CrackfillStage.Degraded, h.stage)
        assertEquals(CrackfillMark.UNDER, h.lastMark)
        assertEquals(1, h.stats.underCount)
    }

    @Test
    fun `excess glaze degrades as overfilled`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(120, 100, 1000L))
        assertEquals(1200, h.state.coveragePerMille)
        assertTrue(h.state.overfilled)
        assertTrue(h.state.filled)
        assertEquals(CrackfillStage.Degraded, h.stage)
        assertEquals(CrackfillMark.OVER, h.lastMark)
        assertEquals(1, h.stats.overCount)
    }

    @Test
    fun `coverage exactly nine eighty is not filled`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(98, 100, 1000L))
        assertEquals(980, h.state.coveragePerMille)
        assertFalse(h.state.filled)
    }

    @Test
    fun `zero crack length lands empty`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(50, 0, 1000L))
        assertEquals(CrackfillStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(CrackfillMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative glaze amount enters failed`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(-1, 100, 1000L))
        assertEquals(CrackfillStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(CrackfillMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative crack length enters failed`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(50, -8, 1000L))
        assertEquals(CrackfillStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(-1, 100, 1000L))
        h.dispatch(CrackfillEvent.FillSet(60, 100, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CrackfillMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(60, 100, 1000L))
        h.dispatch(CrackfillEvent.FillSet(60, 100, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CrackfillMark.IDEMPOTENT, h.lastMark)
        assertEquals(600, h.state.coveragePerMille)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(60, 100, 1000L))
        h.dispatch(CrackfillEvent.Reset)
        assertEquals(CrackfillStage.Empty, h.stage)
        assertEquals(0, h.state.coveragePerMille)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(CrackfillMark.RESET, h.lastMark)
    }

    @Test
    fun `surplus glaze suggests zero supplement`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(200, 100, 1000L))
        assertEquals(2000, h.state.coveragePerMille)
        assertEquals(0, h.state.suggestedAmount)
        assertTrue(h.state.overfilled)
    }

    @Test
    fun `short crack computes needed by integer division`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(9, 10, 1000L))
        assertEquals(900, h.state.coveragePerMille)
        assertEquals(0, h.state.suggestedAmount)
        assertFalse(h.state.filled)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = CrackfillHost()
        h.dispatch(CrackfillEvent.FillSet(60, 100, 1000L))
        h.dispatch(CrackfillEvent.FillSet(120, 100, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["overCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = CrackfillStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
