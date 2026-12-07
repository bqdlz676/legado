package io.legado.app.core.host.jasminestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迎春纹排布间距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class JasminestepHostTest {

    private fun host() = JasminestepHost()

    private fun inspect(h: JasminestepHost, branches: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(branchCount = branches, panelWidth = width, nowMs = nowMs))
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
    fun `normal branches resolve ready`() {
        val h = host()
        inspect(h, 4, 60)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.branchCount)
        assertEquals(60, h.state.panelWidth)
        assertEquals(15, h.state.branchGap)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.needReduce)
        assertEquals(4, h.state.advisedBranches)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("jasminestep-ready", h.state.messageKey)
        assertEquals("jasminestep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `gap exactly six is not reduced`() {
        val h = host()
        inspect(h, 10, 60)
        assertEquals(6, h.state.branchGap)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.needReduce)
        assertEquals(10, h.state.advisedBranches)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `gap just under six reduces branches`() {
        val h = host()
        inspect(h, 11, 60)
        assertEquals(5, h.state.branchGap)
        assertEquals(5, h.state.trailing)
        assertTrue(h.state.needReduce)
        assertEquals(10, h.state.advisedBranches)
        assertEquals(StepReason.TOO_DENSE, h.state.reason)
        assertEquals("jasminestep-too-dense", h.state.messageKey)
        assertEquals("jasminestep-advice-reduce-branches", h.state.adviceKey)
        assertEquals(StepMark.TOO_DENSE, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `dense batch reduces branches`() {
        val h = host()
        inspect(h, 16, 90)
        assertEquals(5, h.state.branchGap)
        assertEquals(10, h.state.trailing)
        assertTrue(h.state.needReduce)
        assertEquals(15, h.state.advisedBranches)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("jasminestep-count-zero", h.state.messageKey)
        assertEquals("jasminestep-advice-set-branches", h.state.adviceKey)
        assertEquals(0, h.state.branchCount)
        assertEquals(60, h.state.panelWidth)
        assertEquals(0, h.state.branchGap)
        assertEquals(0, h.state.trailing)
        assertTrue(h.state.needReduce)
        assertEquals(5, h.state.advisedBranches)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 4, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.WIDTH_ZERO, h.state.reason)
        assertEquals("jasminestep-width-zero", h.state.messageKey)
        assertEquals("jasminestep-advice-set-width", h.state.adviceKey)
        assertEquals(0, h.state.branchGap)
        assertEquals(0, h.state.trailing)
        assertFalse(h.state.needReduce)
        assertEquals(4, h.state.advisedBranches)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 60)
        assertFalse(h.state.resolved)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("jasminestep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 4, -10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 60)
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
        inspect(h, 4, 60)
        inspect(h, 5, 33)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 60)
        inspect(h, 4, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `trailing remainder is preserved`() {
        val h = host()
        inspect(h, 5, 33)
        assertEquals(6, h.state.branchGap)
        assertEquals(3, h.state.trailing)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `large width does not overflow`() {
        val h = host()
        inspect(h, 3, 100000)
        assertEquals(33333, h.state.branchGap)
        assertEquals(1, h.state.trailing)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["widthZeroCount"])
        assertEquals(0, snap["reduceCount"])
    }
}
