package io.legado.app.core.host.knotweedblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓼穗纹空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class KnotweedblankHostTest {

    private fun host() = KnotweedblankHost()

    private fun inspect(h: KnotweedblankHost, length: Int, count: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(spikeLength = length, grainCount = count, panelWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ready input reports no blank`() {
        val h = host()
        inspect(h, 10, 6, 60)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("knotweedblank-ready", h.state.messageKey)
        assertEquals("knotweedblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero length reports empty key`() {
        val h = host()
        inspect(h, 0, 6, 60)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.ZERO_LENGTH, h.state.reason)
        assertEquals("knotweedblank-zero-length", h.state.messageKey)
        assertEquals("knotweedblank-advice-set-length", h.state.adviceKey)
        assertEquals(BlankMark.EMPTY, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero grain reports empty key`() {
        val h = host()
        inspect(h, 10, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.ZERO_GRAIN, h.state.reason)
        assertEquals("knotweedblank-zero-grain", h.state.messageKey)
        assertEquals("knotweedblank-advice-set-grain", h.state.adviceKey)
        assertEquals(BlankMark.EMPTY, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative panel fails as illegal panel`() {
        val h = host()
        inspect(h, 10, 6, -2)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.ILLEGAL_PANEL, h.state.reason)
        assertEquals("knotweedblank-illegal-panel", h.state.messageKey)
        assertEquals("knotweedblank-advice-fix-panel", h.state.adviceKey)
        assertEquals(BlankMark.FAILED, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.illegalPanelCount)
    }

    @Test
    fun `zero panel degrades as zero panel`() {
        val h = host()
        inspect(h, 10, 6, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.ZERO_PANEL, h.state.reason)
        assertEquals("knotweedblank-zero-panel", h.state.messageKey)
        assertEquals("knotweedblank-advice-set-panel", h.state.adviceKey)
        assertEquals(BlankMark.DEGRADED, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `negative length fails as invalid`() {
        val h = host()
        inspect(h, -1, 6, 60)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("knotweedblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative grain fails as invalid`() {
        val h = host()
        inspect(h, 10, -3, 60)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `zero length counter accumulates`() {
        val h = host()
        inspect(h, 0, 6, 60)
        inspect(h, 0, 3, 40)
        assertEquals(2, h.stats.zeroLengthCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `zero grain counter accumulates`() {
        val h = host()
        inspect(h, 10, 0, 60)
        inspect(h, 5, 0, 30)
        assertEquals(2, h.stats.zeroGrainCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `illegal panel counter accumulates`() {
        val h = host()
        inspect(h, 10, 6, -1)
        inspect(h, 5, 3, -4)
        assertEquals(2, h.stats.illegalPanelCount)
        assertEquals(2, h.stats.failedCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 10, 6, 60)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 10, 6, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["zeroLengthCount"])
        assertEquals(0, snap["zeroGrainCount"])
        assertEquals(0, snap["illegalPanelCount"])
    }

    @Test
    fun `counters accumulate across blank kinds`() {
        val h = host()
        inspect(h, 0, 6, 60)
        inspect(h, 10, 0, 60)
        inspect(h, 10, 6, 0)
        assertEquals(1, h.stats.zeroLengthCount)
        assertEquals(1, h.stats.zeroGrainCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 10, 6, 60)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(10, h.state.spikeLength)
        assertEquals(6, h.state.grainCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `captured at passes through now ms`() {
        val h = host()
        inspect(h, 10, 6, 60, 1700000000789L)
        assertEquals(1700000000789L, h.state.capturedAt)
    }
}
