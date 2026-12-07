package io.legado.app.core.host.peachblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桃纹压印空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PeachblankHostTest {

    private fun host() = PeachblankHost()

    private fun inspect(h: PeachblankHost, width: Int, height: Int, count: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(fruitWidth = width, fruitHeight = height, peachCount = count, nowMs = nowMs))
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
        inspect(h, 100, 80, 4)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.fruitWidth)
        assertEquals(80, h.state.fruitHeight)
        assertEquals(4, h.state.peachCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("peachblank-ready", h.state.messageKey)
        assertEquals("peachblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 0, 80, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.WIDTH_ZERO, h.state.reason)
        assertEquals("peachblank-width-zero", h.state.messageKey)
        assertEquals("peachblank-advice-set-width", h.state.adviceKey)
        assertEquals(BlankMark.WIDTH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.state.fruitWidth)
        assertEquals(80, h.state.fruitHeight)
        assertEquals(4, h.state.peachCount)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 100, 80, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals("peachblank-count-zero", h.state.messageKey)
        assertEquals("peachblank-advice-set-count", h.state.adviceKey)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `height negative reports illegal failed`() {
        val h = host()
        inspect(h, 100, -1, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.HEIGHT_ILLEGAL, h.state.reason)
        assertEquals("peachblank-height-illegal", h.state.messageKey)
        assertEquals("peachblank-advice-check-height", h.state.adviceKey)
        assertEquals(BlankMark.HEIGHT_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.heightIllegalCount)
    }

    @Test
    fun `width negative reports invalid failed`() {
        val h = host()
        inspect(h, -3, 80, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("peachblank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count negative reports invalid failed`() {
        val h = host()
        inspect(h, 100, 80, -2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `width zero takes precedence over count zero`() {
        val h = host()
        inspect(h, 0, 80, 0)
        assertEquals(BlankReason.WIDTH_ZERO, h.state.reason)
        assertEquals(BlankMark.WIDTH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `height illegal takes precedence over width zero`() {
        val h = host()
        inspect(h, 0, -1, 2)
        assertEquals(BlankReason.HEIGHT_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.HEIGHT_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 100, 80, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `empty count accumulates across inspects`() {
        val h = host()
        inspect(h, 0, 80, 4)
        inspect(h, 100, 80, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.widthZeroCount)
        assertEquals(1, h.stats.countZeroCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 80, 4)
        inspect(h, 100, -2, 4)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(1, h.stats.heightIllegalCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `ready count accumulates`() {
        val h = host()
        inspect(h, 100, 80, 4)
        inspect(h, 50, 50, 2)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `zero width preserves other inputs in resolution`() {
        val h = host()
        inspect(h, 0, 66, 7)
        assertEquals(0, h.state.fruitWidth)
        assertEquals(66, h.state.fruitHeight)
        assertEquals(7, h.state.peachCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 100, 80, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["widthZeroCount"])
        assertEquals(0, snap["heightIllegalCount"])
        assertEquals(0, snap["countZeroCount"])
    }
}
