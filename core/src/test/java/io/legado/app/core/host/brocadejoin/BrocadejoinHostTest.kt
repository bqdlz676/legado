package io.legado.app.core.host.brocadejoin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锦地压印·接缝对齐纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BrocadejoinHostTest {

    private fun host() = BrocadejoinHost()

    private fun inspect(
        h: BrocadejoinHost,
        seamA: Int,
        seamB: Int,
        lineW: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(JoinEvent.Inspect(seamA, seamB, lineW, nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(JoinReason.READY, h.state.reason)
        assertEquals(JoinStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `identical seams align ready`() {
        val h = host()
        inspect(h, 40, 40, 4)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.diff)
        assertTrue(h.state.aligned)
        assertEquals(0, h.state.mismatchCount)
        assertEquals(0, h.state.suggestedOffset)
        assertEquals(JoinReason.READY, h.state.reason)
        assertEquals("brocadejoin-ready", h.state.messageKey)
        assertEquals("brocadejoin-advice-none", h.state.adviceKey)
        assertEquals(JoinMark.READY, h.lastMark)
        assertEquals(JoinStage.Ready, h.stage)
    }

    @Test
    fun `seams off by one still align`() {
        val h = host()
        inspect(h, 40, 41, 4)
        assertEquals(1, h.state.diff)
        assertTrue(h.state.aligned)
        assertEquals(0, h.state.mismatchCount)
        assertEquals(-1, h.state.suggestedOffset)
        assertEquals(JoinStage.Ready, h.stage)
    }

    @Test
    fun `seams off by two degrade misaligned`() {
        val h = host()
        inspect(h, 40, 42, 4)
        assertEquals(2, h.state.diff)
        assertFalse(h.state.aligned)
        assertEquals(1, h.state.mismatchCount)
        assertEquals(-2, h.state.suggestedOffset)
        assertEquals(JoinReason.MISALIGNED, h.state.reason)
        assertEquals("brocadejoin-misaligned", h.state.messageKey)
        assertEquals("brocadejoin-advice-shift", h.state.adviceKey)
        assertEquals(JoinMark.MISALIGNED, h.lastMark)
        assertEquals(JoinStage.Degraded, h.stage)
    }

    @Test
    fun `mismatch count stays one for one pair`() {
        val h = host()
        inspect(h, 40, 45, 4)
        assertEquals(5, h.state.diff)
        assertEquals(1, h.state.mismatchCount)
        assertEquals(JoinStage.Degraded, h.stage)
        assertEquals(1, h.stats.mismatchSessionCount)
    }

    @Test
    fun `seam gap over twice line width breaks failed`() {
        val h = host()
        inspect(h, 42, 37, 2)
        assertEquals(5, h.state.diff)
        assertFalse(h.state.aligned)
        assertEquals(1, h.state.mismatchCount)
        assertEquals(5, h.state.suggestedOffset)
        assertEquals(JoinReason.BROKEN, h.state.reason)
        assertEquals("brocadejoin-broken", h.state.messageKey)
        assertEquals("brocadejoin-advice-realign", h.state.adviceKey)
        assertEquals(JoinMark.BROKEN, h.lastMark)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(3, h.reasonCode)
        assertEquals(1, h.stats.brokenCount)
    }

    @Test
    fun `both zero seams report empty`() {
        val h = host()
        inspect(h, 0, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(JoinReason.EMPTY_SEAM, h.state.reason)
        assertEquals("brocadejoin-empty-seam", h.state.messageKey)
        assertEquals("brocadejoin-advice-set-seam", h.state.adviceKey)
        assertEquals(JoinMark.EMPTY_SEAM, h.lastMark)
        assertEquals(JoinStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative seam a fails`() {
        val h = host()
        inspect(h, -1, 40, 4)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals("brocadejoin-invalid-input", h.lastHint)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative seam b fails`() {
        val h = host()
        inspect(h, 40, -1, 4)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero line width fails with line zero code`() {
        val h = host()
        inspect(h, 40, 40, 0)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals("brocadejoin-line-zero", h.lastHint)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative line width fails`() {
        val h = host()
        inspect(h, 40, 40, -1)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `offset points from b toward a`() {
        val h = host()
        inspect(h, 40, 37, 4)
        assertEquals(3, h.state.diff)
        assertEquals(3, h.state.suggestedOffset)
        assertEquals(JoinStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 40, 40, 4)
        h.dispatch(JoinEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.diff)
        assertEquals(JoinStage.Empty, h.stage)
        assertEquals(JoinMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `stats count ready degraded broken empty`() {
        val h = host()
        inspect(h, 40, 40, 4)
        inspect(h, 40, 42, 4)
        inspect(h, 42, 37, 2)
        inspect(h, 0, 0, 4)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(4, h.stats.eventTotal)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val h = host()
        inspect(h, 40, 40, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["brokenCount"])
        assertEquals(7, snap.size)
    }
}
