package io.legado.app.core.host.curlblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 螭龙卷身空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CurlblankHostTest {

    private fun host() = CurlblankHost()

    private fun inspect(h: CurlblankHost, body: Int, coil: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(bodyLength = body, coilCount = coil, lineWidth = width, nowMs = nowMs))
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
    fun `all valid inputs resolve ready`() {
        val h = host()
        inspect(h, 100, 4, 6)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("curlblank-ready", h.state.messageKey)
        assertEquals("curlblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero body length reports empty key`() {
        val h = host()
        inspect(h, 0, 4, 6)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.BODY_ZERO, h.state.reason)
        assertEquals("curlblank-body-zero", h.state.messageKey)
        assertEquals("curlblank-advice-set-body", h.state.adviceKey)
        assertEquals(4, h.state.coilCount)
        assertEquals(6, h.state.lineWidth)
        assertEquals(BlankMark.BODY_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.bodyZeroCount)
    }

    @Test
    fun `zero coil count reports empty key`() {
        val h = host()
        inspect(h, 100, 0, 6)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.COIL_ZERO, h.state.reason)
        assertEquals("curlblank-coil-zero", h.state.messageKey)
        assertEquals("curlblank-advice-set-coil", h.state.adviceKey)
        assertEquals(100, h.state.bodyLength)
        assertEquals(6, h.state.lineWidth)
        assertEquals(BlankMark.COIL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.coilZeroCount)
    }

    @Test
    fun `zero line width reports empty key`() {
        val h = host()
        inspect(h, 100, 4, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.WIDTH_INVALID, h.state.reason)
        assertEquals("curlblank-width-invalid", h.state.messageKey)
        assertEquals("curlblank-advice-set-width", h.state.adviceKey)
        assertEquals(100, h.state.bodyLength)
        assertEquals(4, h.state.coilCount)
        assertEquals(BlankMark.WIDTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.widthInvalidCount)
    }

    @Test
    fun `negative body length fails`() {
        val h = host()
        inspect(h, -1, 4, 6)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("curlblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative coil count fails`() {
        val h = host()
        inspect(h, 100, -1, 6)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative line width fails`() {
        val h = host()
        inspect(h, 100, 4, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `body zero takes priority over coil zero`() {
        val h = host()
        inspect(h, 0, 0, 6)
        assertEquals(BlankReason.BODY_ZERO, h.state.reason)
        assertEquals(BlankMark.BODY_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `coil zero takes priority over width invalid`() {
        val h = host()
        inspect(h, 100, 0, 0)
        assertEquals(BlankReason.COIL_ZERO, h.state.reason)
        assertEquals(BlankMark.COIL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 100, 4, 6)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 100, 4, 6)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["bodyZeroCount"])
        assertEquals(0, snap["coilZeroCount"])
        assertEquals(0, snap["widthInvalidCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 4, 6)
        inspect(h, 100, 0, 6)
        inspect(h, 100, 4, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.bodyZeroCount)
        assertEquals(1, h.stats.coilZeroCount)
        assertEquals(1, h.stats.widthInvalidCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 100, 4, 6)
        inspect(h, -2, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.bodyLength)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `width invalid advice key asks to set width`() {
        val h = host()
        inspect(h, 100, 4, 0)
        assertEquals("curlblank-advice-set-width", h.state.adviceKey)
        assertEquals(BlankReason.WIDTH_INVALID, h.state.reason)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 100, 4, 6)
        inspect(h, 0, 4, 6)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
