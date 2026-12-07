package io.legado.app.core.host.pearstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梨花纹压印枝上布花纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PearstepHostTest {

    private fun host() = PearstepHost()

    private fun inspect(h: PearstepHost, count: Int, branch: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(flowerCount = count, branchLength = branch, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal spacing resolves ready`() {
        val h = host()
        inspect(h, 5, 100, 10)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.flowerCount)
        assertEquals(100, h.state.branchLength)
        assertEquals(10, h.state.flowerDiameter)
        assertEquals(20, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(5, h.state.suggestedCount)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("pearstep-ready", h.state.messageKey)
        assertEquals("pearstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing exactly diameter is not reduce`() {
        val h = host()
        inspect(h, 5, 50, 10)
        assertEquals(10, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(5, h.state.suggestedCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `dense spacing reduces`() {
        val h = host()
        inspect(h, 5, 30, 10)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertTrue(h.state.needReduce)
        assertEquals(3, h.state.suggestedCount)
        assertEquals(StepReason.REDUCE, h.state.reason)
        assertEquals("pearstep-reduce", h.state.messageKey)
        assertEquals("pearstep-advice-reduce-flowers", h.state.adviceKey)
        assertEquals(StepMark.REDUCE, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `remainder carries zero head length`() {
        val h = host()
        inspect(h, 5, 37, 20)
        assertEquals(7, h.state.spacing)
        assertEquals(2, h.state.remainder)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.suggestedCount)
    }

    @Test
    fun `flower count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 100, 10)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("pearstep-count-zero", h.state.messageKey)
        assertEquals("pearstep-advice-set-flowers", h.state.adviceKey)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.suggestedCount)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 5, 100, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.DIAM_ZERO, h.state.reason)
        assertEquals("pearstep-diameter-zero", h.state.messageKey)
        assertEquals("pearstep-advice-check-diameter", h.state.adviceKey)
        assertEquals(20, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(StepMark.DIAM_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 100, 10)
        assertFalse(h.state.resolved)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("pearstep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative branch fails`() {
        val h = host()
        inspect(h, 5, -1, 10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 5, 100, -1)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 5, 100, 10)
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
        inspect(h, 5, 100, 10)
        inspect(h, 4, 80, 10)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10, 10)
        inspect(h, 1, -1, 10)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `spacing truncates to integer quotient`() {
        val h = host()
        inspect(h, 3, 10, 10)
        assertEquals(3, h.state.spacing)
        assertEquals(1, h.state.remainder)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.suggestedCount)
    }

    @Test
    fun `reduce suggested count bounds by diameter`() {
        val h = host()
        inspect(h, 5, 40, 10)
        assertEquals(8, h.state.spacing)
        assertTrue(h.state.needReduce)
        assertEquals(4, h.state.suggestedCount)
        assertEquals(1, h.stats.reduceCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 5, 100, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["diamZeroCount"])
    }
}
