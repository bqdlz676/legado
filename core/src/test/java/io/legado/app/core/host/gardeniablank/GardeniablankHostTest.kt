package io.legado.app.core.host.gardeniablank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栀子纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GardeniablankHostTest {

    private fun host() = GardeniablankHost()

    private fun inspect(h: GardeniablankHost, count: Int, diameter: Int, rings: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = count, flowerDiameter = diameter, ringCount = rings, nowMs = nowMs))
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
        inspect(h, 6, 120, 2)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(120, h.state.flowerDiameter)
        assertEquals(2, h.state.ringCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("gardeniablank-ready", h.state.messageKey)
        assertEquals("gardeniablank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `petal count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 120, 2)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals("gardeniablank-count-zero", h.state.messageKey)
        assertEquals("gardeniablank-advice-set-count", h.state.adviceKey)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(120, h.state.flowerDiameter)
        assertEquals(2, h.state.ringCount)
    }

    @Test
    fun `ring count zero reports empty key`() {
        val h = host()
        inspect(h, 6, 120, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.RING_ZERO, h.state.reason)
        assertEquals("gardeniablank-ring-zero", h.state.messageKey)
        assertEquals("gardeniablank-advice-set-rings", h.state.adviceKey)
        assertEquals(BlankMark.RING_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(6, h.state.petalCount)
        assertEquals(120, h.state.flowerDiameter)
    }

    @Test
    fun `negative diameter reports illegal failed`() {
        val h = host()
        inspect(h, 6, -1, 2)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals("gardeniablank-diameter-illegal", h.state.messageKey)
        assertEquals("gardeniablank-advice-check-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.diameterIllegalCount)
    }

    @Test
    fun `negative petal count reports invalid failed`() {
        val h = host()
        inspect(h, -1, 120, 2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("gardeniablank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative ring count reports invalid failed`() {
        val h = host()
        inspect(h, 6, 120, -2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count zero takes precedence over ring zero`() {
        val h = host()
        inspect(h, 0, 120, 0)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `diameter illegal takes precedence over count zero`() {
        val h = host()
        inspect(h, 0, -1, 2)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `invalid negative takes precedence over diameter illegal`() {
        val h = host()
        inspect(h, -1, -1, 2)
        assertEquals(BlankReason.INVALID, h.state.reason)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 120, 2)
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
        inspect(h, 0, 120, 2)
        inspect(h, 6, 120, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.countZeroCount)
        assertEquals(1, h.stats.ringZeroCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `ready count accumulates`() {
        val h = host()
        inspect(h, 6, 120, 2)
        inspect(h, 3, 60, 1)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `count zero preserves other inputs`() {
        val h = host()
        inspect(h, 0, 66, 3)
        assertEquals(0, h.state.petalCount)
        assertEquals(66, h.state.flowerDiameter)
        assertEquals(3, h.state.ringCount)
    }

    @Test
    fun `ring zero preserves other inputs`() {
        val h = host()
        inspect(h, 7, 88, 0)
        assertEquals(7, h.state.petalCount)
        assertEquals(88, h.state.flowerDiameter)
        assertEquals(0, h.state.ringCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 120, 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["ringZeroCount"])
        assertEquals(0, snap["diameterIllegalCount"])
    }

    @Test
    fun `花径为零合法最小非零瓣圈归就绪`() {
        val zeroDiameter = host()
        inspect(zeroDiameter, 6, 0, 2)
        assertTrue(zeroDiameter.state.resolved)
        assertEquals(BlankStage.Ready, zeroDiameter.stage)

        val minimal = host()
        inspect(minimal, 1, 60, 1)
        assertTrue(minimal.state.resolved)
        assertEquals(BlankReason.READY, minimal.state.reason)
    }

    @Test
    fun `综合批次就绪空态非法各分项计数回查`() {
        val h = host()
        inspect(h, 6, 120, 2)
        inspect(h, 0, 120, 2)
        inspect(h, 6, 120, 0)
        inspect(h, 6, -1, 2)
        inspect(h, -1, 120, 2)
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.emptyCount)
        assertEquals(1, s.countZeroCount)
        assertEquals(1, s.ringZeroCount)
        assertEquals(1, s.diameterIllegalCount)
        assertEquals(2, s.invalidCount)

        h.dispatch(BlankEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(BlankStage.Empty, h.stage)
    }
}
