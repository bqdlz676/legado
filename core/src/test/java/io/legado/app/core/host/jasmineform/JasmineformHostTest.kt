package io.legado.app.core.host.jasmineform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迎春纹花形配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class JasmineformHostTest {

    private fun host() = JasmineformHost()

    private fun inspect(h: JasmineformHost, flowers: Int, length: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(flowerCount = flowers, branchLength = length, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal flowers resolve ready`() {
        val h = host()
        inspect(h, 6, 120, 12)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.flowerCount)
        assertEquals(120, h.state.branchLength)
        assertEquals(12, h.state.flowerDiameter)
        assertEquals(20, h.state.layerHeight)
        assertEquals(8, h.state.flowerGap)
        assertFalse(h.state.crowded)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("jasmineform-ready", h.state.messageKey)
        assertEquals("jasmineform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `layer exactly equals diameter is not crowded`() {
        val h = host()
        inspect(h, 6, 72, 12)
        assertEquals(12, h.state.layerHeight)
        assertEquals(0, h.state.flowerGap)
        assertFalse(h.state.crowded)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `layer just under diameter crowds`() {
        val h = host()
        inspect(h, 6, 66, 12)
        assertEquals(11, h.state.layerHeight)
        assertEquals(-1, h.state.flowerGap)
        assertTrue(h.state.crowded)
        assertEquals(5, h.state.advisedCount)
        assertEquals(FormReason.CROWDED, h.state.reason)
        assertEquals("jasmineform-crowded", h.state.messageKey)
        assertEquals("jasmineform-advice-reduce-flowers", h.state.adviceKey)
        assertEquals(FormMark.CROWDED, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `high count crowds`() {
        val h = host()
        inspect(h, 10, 100, 12)
        assertEquals(10, h.state.layerHeight)
        assertEquals(-2, h.state.flowerGap)
        assertTrue(h.state.crowded)
        assertEquals(8, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `flower zero reports empty key`() {
        val h = host()
        inspect(h, 0, 80, 12)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.FLOWER_ZERO, h.state.reason)
        assertEquals("jasmineform-flower-zero", h.state.messageKey)
        assertEquals("jasmineform-advice-set-flowers", h.state.adviceKey)
        assertEquals(0, h.state.flowerCount)
        assertEquals(80, h.state.branchLength)
        assertEquals(0, h.state.layerHeight)
        assertEquals(-12, h.state.flowerGap)
        assertTrue(h.state.crowded)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormMark.FLOWER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 6, 80, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("jasmineform-diameter-zero", h.state.messageKey)
        assertEquals("jasmineform-advice-set-diameter", h.state.adviceKey)
        assertEquals(13, h.state.layerHeight)
        assertEquals(13, h.state.flowerGap)
        assertFalse(h.state.crowded)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `length zero reports empty key`() {
        val h = host()
        inspect(h, 6, 0, 12)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.LENGTH_ZERO, h.state.reason)
        assertEquals("jasmineform-length-zero", h.state.messageKey)
        assertEquals("jasmineform-advice-set-length", h.state.adviceKey)
        assertEquals(0, h.state.layerHeight)
        assertEquals(-12, h.state.flowerGap)
        assertTrue(h.state.crowded)
        assertEquals(FormMark.LENGTH_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative flowers fails`() {
        val h = host()
        inspect(h, -1, 80, 12)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("jasmineform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 6, -5, 12)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 6, 80, -3)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 120, 12)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 6, 120, 12)
        inspect(h, 5, 90, 10)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10, 12)
        inspect(h, 10, -1, 12)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `large dimensions do not overflow`() {
        val h = host()
        inspect(h, 5, 100000, 20)
        assertEquals(20000, h.state.layerHeight)
        assertEquals(19980, h.state.flowerGap)
        assertFalse(h.state.crowded)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 120, 12)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["flowerZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
        assertEquals(0, snap["lengthZeroCount"])
        assertEquals(0, snap["crowdedCount"])
    }
}
