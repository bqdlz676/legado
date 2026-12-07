package io.legado.app.core.host.magnolstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玉兰纹枝上布花纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MagnolstepHostTest {

    private fun host() = MagnolstepHost()

    private fun inspect(h: MagnolstepHost, count: Int, length: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(flowerCount = count, branchLength = length, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `four flowers on hundred branch resolve ready`() {
        val h = host()
        inspect(h, 4, 100, 20)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.flowerCount)
        assertEquals(100, h.state.branchLength)
        assertEquals(20, h.state.flowerDiameter)
        assertEquals(25, h.state.pitchPerFlower)
        assertEquals(0, h.state.tailLength)
        assertFalse(h.state.tooDense)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("magnolstep-ready", h.state.messageKey)
        assertEquals("magnolstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(4, h.state.advisedCount)
    }

    @Test
    fun `five flowers pitch twenty below diameter twenty five flags dense`() {
        val h = host()
        inspect(h, 5, 100, 25)
        assertEquals(20, h.state.pitchPerFlower)
        assertEquals(0, h.state.tailLength)
        assertTrue(h.state.tooDense)
        assertEquals(StepReason.TOO_DENSE, h.state.reason)
        assertEquals("magnolstep-too-dense", h.state.messageKey)
        assertEquals("magnolstep-advice-reduce-flower", h.state.adviceKey)
        assertEquals(StepMark.TOO_DENSE, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(4, h.state.advisedCount)
    }

    @Test
    fun `remainder after last flower is one`() {
        val h = host()
        inspect(h, 4, 97, 20)
        assertEquals(24, h.state.pitchPerFlower)
        assertEquals(1, h.state.tailLength)
        assertFalse(h.state.tooDense)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `pitch equal diameter is not dense`() {
        val h = host()
        inspect(h, 5, 100, 20)
        assertEquals(20, h.state.pitchPerFlower)
        assertEquals(0, h.state.tailLength)
        assertFalse(h.state.tooDense)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `single flower pitch equals branch length`() {
        val h = host()
        inspect(h, 1, 80, 15)
        assertEquals(80, h.state.pitchPerFlower)
        assertEquals(0, h.state.tailLength)
        assertEquals(1, h.state.advisedCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `remainder three after integer division`() {
        val h = host()
        inspect(h, 4, 103, 20)
        assertEquals(25, h.state.pitchPerFlower)
        assertEquals(3, h.state.tailLength)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 100, 20)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("magnolstep-count-zero", h.state.messageKey)
        assertEquals("magnolstep-advice-set-count", h.state.adviceKey)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(4, h.state.advisedCount)
    }

    @Test
    fun `branch length zero reports empty key`() {
        val h = host()
        inspect(h, 4, 0, 20)
        assertEquals(StepReason.LENGTH_ZERO, h.state.reason)
        assertEquals("magnolstep-length-zero", h.state.messageKey)
        assertEquals("magnolstep-advice-set-length", h.state.adviceKey)
        assertEquals(StepMark.LENGTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.state.pitchPerFlower)
    }

    @Test
    fun `diameter zero reports empty key and keeps pitch`() {
        val h = host()
        inspect(h, 6, 60, 0)
        assertEquals(StepReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("magnolstep-diameter-zero", h.state.messageKey)
        assertEquals("magnolstep-advice-set-diameter", h.state.adviceKey)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(10, h.state.pitchPerFlower)
        assertEquals(0, h.state.tailLength)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 100, 20)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("magnolstep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 4, -5, 20)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 4, 100, -2)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count zero takes precedence over length zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 100, 20)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 4, 100, 20)
        inspect(h, 5, 100, 20)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `dense count accumulates`() {
        val h = host()
        inspect(h, 5, 100, 25)
        inspect(h, 8, 100, 30)
        assertEquals(2, h.stats.denseCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 100, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["denseCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["lengthZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
    }
}
