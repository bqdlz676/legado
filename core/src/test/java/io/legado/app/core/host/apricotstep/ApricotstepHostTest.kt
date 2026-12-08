package io.legado.app.core.host.apricotstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 杏花纹排布间距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ApricotstepHostTest {

    private fun host() = ApricotstepHost()

    private fun inspect(h: ApricotstepHost, count: Int, length: Int, diameter: Int, nowMs: Long = 0L) {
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
    fun `roomy spacing resolves ready`() {
        val h = host()
        inspect(h, 4, 100, 10)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.flowerCount)
        assertEquals(100, h.state.branchLength)
        assertEquals(10, h.state.flowerDiameter)
        assertEquals(25, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(4, h.state.advisedCount)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("apricotstep-ready", h.state.messageKey)
        assertEquals("apricotstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing equal diameter is not crowded`() {
        val h = host()
        inspect(h, 5, 50, 10)
        assertEquals(10, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(5, h.state.advisedCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing under diameter reduces flowers`() {
        val h = host()
        inspect(h, 8, 60, 10)
        assertEquals(7, h.state.spacing)
        assertEquals(4, h.state.trailing)
        assertTrue(h.state.crowded)
        assertEquals(6, h.state.advisedCount)
        assertEquals(StepReason.CROWDED, h.state.reason)
        assertEquals("apricotstep-crowded", h.state.messageKey)
        assertEquals("apricotstep-advice-reduce-flowers", h.state.adviceKey)
        assertEquals(StepMark.CROWDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `trailing remainder kept as integer`() {
        val h = host()
        inspect(h, 3, 100, 20)
        assertEquals(33, h.state.spacing)
        assertEquals(1, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(3, h.state.advisedCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 50, 10)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("apricotstep-count-zero", h.state.messageKey)
        assertEquals("apricotstep-advice-set-count", h.state.adviceKey)
        assertEquals(0, h.state.flowerCount)
        assertEquals(50, h.state.branchLength)
        assertEquals(10, h.state.flowerDiameter)
        assertTrue(h.state.crowded)
        assertEquals(5, h.state.advisedCount)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 4, 100, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("apricotstep-diameter-zero", h.state.messageKey)
        assertEquals("apricotstep-advice-set-diameter", h.state.adviceKey)
        assertEquals(25, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.crowded)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `length zero reports empty key`() {
        val h = host()
        inspect(h, 4, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.LENGTH_ZERO, h.state.reason)
        assertEquals("apricotstep-length-zero", h.state.messageKey)
        assertEquals("apricotstep-advice-set-length", h.state.adviceKey)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.trailing)
        assertTrue(h.state.crowded)
        assertEquals(StepMark.LENGTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -2, 50, 10)
        assertFalse(h.state.resolved)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("apricotstep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 4, -1, 10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 4, 50, -3)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 100, 10)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 50, 10)
        inspect(h, 4, -1, 10)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 100, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
        assertEquals(0, snap["lengthZeroCount"])
        assertEquals(0, snap["crowdedCount"])
    }
}
