package io.legado.app.core.host.magnolblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玉兰纹空态分诊纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MagnolblankHostTest {

    private fun host() = MagnolblankHost()

    private fun inspect(h: MagnolblankHost, petals: Int, diameter: Int, flowers: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = petals, flowerDiameter = diameter, flowerCount = flowers, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.NONE, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid inputs resolve ready with none key`() {
        val h = host()
        inspect(h, 6, 30, 4)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(30, h.state.flowerDiameter)
        assertEquals(4, h.state.flowerCount)
        assertEquals(BlankReason.NONE, h.state.reason)
        assertEquals("magnolblank-none", h.state.messageKey)
        assertEquals("magnolblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.NONE, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(0, h.state.hitCode)
    }

    @Test
    fun `petal zero reports empty key`() {
        val h = host()
        inspect(h, 0, 30, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("magnolblank-petal-zero", h.state.messageKey)
        assertEquals("magnolblank-advice-set-petal", h.state.adviceKey)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.state.hitCode)
    }

    @Test
    fun `flower zero reports empty key`() {
        val h = host()
        inspect(h, 6, 30, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("magnolblank-flower-zero", h.state.messageKey)
        assertEquals("magnolblank-advice-set-flower", h.state.adviceKey)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(3, h.state.hitCode)
    }

    @Test
    fun `diameter zero reports invalid key`() {
        val h = host()
        inspect(h, 6, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_INVALID, h.state.reason)
        assertEquals("magnolblank-diameter-invalid", h.state.messageKey)
        assertEquals("magnolblank-advice-check-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.state.hitCode)
    }

    @Test
    fun `negative diameter reports invalid key`() {
        val h = host()
        inspect(h, 6, -1, 4)
        assertEquals(BlankReason.DIAMETER_INVALID, h.state.reason)
        assertEquals("magnolblank-diameter-invalid", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.state.hitCode)
    }

    @Test
    fun `petal and flower both zero flags double blank degraded`() {
        val h = host()
        inspect(h, 0, 30, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DOUBLE_BLANK, h.state.reason)
        assertEquals("magnolblank-double-blank", h.state.messageKey)
        assertEquals("magnolblank-advice-both", h.state.adviceKey)
        assertEquals(BlankMark.DOUBLE_BLANK, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(4, h.state.hitCode)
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
    fun `flower zero takes precedence over diameter zero`() {
        val h = host()
        inspect(h, 6, 0, 0)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative petal count fails`() {
        val h = host()
        inspect(h, -1, 30, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("magnolblank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative flower count fails`() {
        val h = host()
        inspect(h, 6, 30, -2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 30, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 6, 30, 4)
        inspect(h, 8, 25, 5)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `single blank count accumulates`() {
        val h = host()
        inspect(h, 0, 30, 4)
        inspect(h, 6, 30, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `double blank count accumulates`() {
        val h = host()
        inspect(h, 0, 30, 0)
        inspect(h, 0, 20, 0)
        assertEquals(2, h.stats.doubleBlankCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `diameter invalid count accumulates`() {
        val h = host()
        inspect(h, 6, 0, 4)
        inspect(h, 6, -3, 4)
        assertEquals(2, h.stats.diameterInvalidCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 30, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["flowerZeroCount"])
        assertEquals(0, snap["diameterInvalidCount"])
        assertEquals(0, snap["doubleBlankCount"])
    }
}
