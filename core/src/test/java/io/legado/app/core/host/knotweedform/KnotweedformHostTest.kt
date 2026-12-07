package io.legado.app.core.host.knotweedform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓼穗纹穗形纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class KnotweedformHostTest {

    private fun host() = KnotweedformHost()

    private fun inspect(h: KnotweedformHost, length: Int, count: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(spikeLength = length, grainCount = count, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ready arrangement carries spacing width and keys`() {
        val h = host()
        inspect(h, 10, 6)
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.spacing)
        assertEquals(12, h.state.spikeWidth)
        assertFalse(h.state.dense)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("knotweedform-ready", h.state.messageKey)
        assertEquals("knotweedform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `spacing at two boundary is not dense`() {
        val h = host()
        inspect(h, 11, 6)
        assertEquals(2, h.state.spacing)
        assertEquals(12, h.state.spikeWidth)
        assertFalse(h.state.dense)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `dense arrangement degrades with cut grain advice`() {
        val h = host()
        inspect(h, 5, 6)
        assertFalse(h.state.resolved)
        assertEquals(1, h.state.spacing)
        assertEquals(6, h.state.spikeWidth)
        assertTrue(h.state.dense)
        assertEquals(FormReason.DENSE, h.state.reason)
        assertEquals("knotweedform-dense", h.state.messageKey)
        assertEquals("knotweedform-advice-cut-grain", h.state.adviceKey)
        assertEquals(FormMark.DENSE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `single grain degrades as single`() {
        val h = host()
        inspect(h, 10, 1)
        assertFalse(h.state.resolved)
        assertEquals(10, h.state.spacing)
        assertEquals(10, h.state.spikeWidth)
        assertFalse(h.state.dense)
        assertEquals(FormReason.SINGLE, h.state.reason)
        assertEquals("knotweedform-single", h.state.messageKey)
        assertEquals("knotweedform-advice-add-grain", h.state.adviceKey)
        assertEquals(FormMark.SINGLE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `zero grain reports empty key`() {
        val h = host()
        inspect(h, 10, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.NO_GRAIN, h.state.reason)
        assertEquals("knotweedform-no-grain", h.state.messageKey)
        assertEquals("knotweedform-advice-set-grain", h.state.adviceKey)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.spikeWidth)
        assertEquals(FormMark.EMPTY, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `zero length reports empty key`() {
        val h = host()
        inspect(h, 0, 6)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.NO_LENGTH, h.state.reason)
        assertEquals("knotweedform-no-length", h.state.messageKey)
        assertEquals("knotweedform-advice-set-length", h.state.adviceKey)
        assertEquals(FormMark.EMPTY, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, -1, 6)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("knotweedform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative grain count fails`() {
        val h = host()
        inspect(h, 10, -3)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 10, 6)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 10, 6)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["denseCount"])
        assertEquals(0, snap["singleCount"])
    }

    @Test
    fun `counters accumulate across dense single and empty inspects`() {
        val h = host()
        inspect(h, 5, 6)
        inspect(h, 10, 1)
        inspect(h, 10, 0)
        assertEquals(1, h.stats.denseCount)
        assertEquals(1, h.stats.singleCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 10, 6)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(10, h.state.spikeLength)
        assertEquals(6, h.state.grainCount)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `spacing and width use integer division`() {
        val h = host()
        inspect(h, 20, 7)
        assertEquals(3, h.state.spacing)
        assertEquals(21, h.state.spikeWidth)
        assertFalse(h.state.dense)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 10, 6)
        inspect(h, 5, 6)
        h.dispatch(FormEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `captured at passes through now ms`() {
        val h = host()
        inspect(h, 10, 6, 1700000000000L)
        assertEquals(1700000000000L, h.state.capturedAt)
    }
}
