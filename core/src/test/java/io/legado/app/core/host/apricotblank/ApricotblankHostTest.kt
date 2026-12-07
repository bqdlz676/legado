package io.legado.app.core.host.apricotblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 杏花纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ApricotblankHostTest {

    private fun host() = ApricotblankHost()

    private fun inspect(h: ApricotblankHost, petals: Int, diameter: Int, count: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = petals, flowerDiameter = diameter, flowerCount = count, nowMs = nowMs))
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
        inspect(h, 6, 20, 4)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(20, h.state.flowerDiameter)
        assertEquals(4, h.state.flowerCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("apricotblank-ready", h.state.messageKey)
        assertEquals("apricotblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `petal zero reports empty key`() {
        val h = host()
        inspect(h, 0, 20, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("apricotblank-petal-zero", h.state.messageKey)
        assertEquals("apricotblank-advice-set-petals", h.state.adviceKey)
        assertEquals(0, h.state.petalCount)
        assertEquals(20, h.state.flowerDiameter)
        assertEquals(4, h.state.flowerCount)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero reports illegal empty key`() {
        val h = host()
        inspect(h, 6, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals("apricotblank-diameter-illegal", h.state.messageKey)
        assertEquals("apricotblank-advice-set-diameter", h.state.adviceKey)
        assertEquals(6, h.state.petalCount)
        assertEquals(0, h.state.flowerDiameter)
        assertEquals(4, h.state.flowerCount)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 6, 20, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals("apricotblank-count-zero", h.state.messageKey)
        assertEquals("apricotblank-advice-set-count", h.state.adviceKey)
        assertEquals(6, h.state.petalCount)
        assertEquals(20, h.state.flowerDiameter)
        assertEquals(0, h.state.flowerCount)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative diameter reports illegal failed`() {
        val h = host()
        inspect(h, 6, -1, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals("apricotblank-diameter-illegal", h.state.messageKey)
        assertEquals("apricotblank-advice-check-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.diameterIllegalCount)
    }

    @Test
    fun `negative petals reports invalid failed`() {
        val h = host()
        inspect(h, -3, 20, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("apricotblank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `petal zero takes precedence over diameter zero`() {
        val h = host()
        inspect(h, 0, 0, 4)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero takes precedence over count zero`() {
        val h = host()
        inspect(h, 6, 0, 0)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative diameter outranks petal zero`() {
        val h = host()
        inspect(h, 0, -1, 4)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 20, 4)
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
        inspect(h, 0, 20, 4)
        inspect(h, 6, 20, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(1, h.stats.countZeroCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -3, 20, 4)
        inspect(h, 6, -1, 4)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(1, h.stats.diameterIllegalCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 20, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diameterIllegalCount"])
        assertEquals(0, snap["countZeroCount"])
    }
}
