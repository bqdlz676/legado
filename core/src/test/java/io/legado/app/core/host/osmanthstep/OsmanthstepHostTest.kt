package io.legado.app.core.host.osmanthstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桂花纹枝节排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OsmanthstepHostTest {

    private fun host() = OsmanthstepHost()

    private fun inspect(h: OsmanthstepHost, branchCount: Int, branchLength: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(branchCount = branchCount, branchLength = branchLength, nowMs = nowMs))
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
    fun `ready pitch and remainder echo inputs`() {
        val h = host()
        inspect(h, 4, 20)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.nodePitch)
        assertEquals(0, h.state.tailRemainder)
        assertFalse(h.state.reduceBranches)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("osmanthstep-ready", h.state.messageKey)
        assertEquals("osmanthstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `crowded pitch under nominal grain degrades`() {
        val h = host()
        inspect(h, 4, 10)
        assertFalse(h.state.resolved)
        assertEquals(2, h.state.nodePitch)
        assertEquals(2, h.state.tailRemainder)
        assertTrue(h.state.reduceBranches)
        assertEquals(StepReason.CROWDED, h.state.reason)
        assertEquals("osmanthstep-reduce-branches", h.state.messageKey)
        assertEquals("osmanthstep-advice-cut-branch", h.state.adviceKey)
        assertEquals(StepMark.CROWDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `boundary pitch equal grain ready`() {
        val h = host()
        inspect(h, 4, 16)
        assertEquals(4, h.state.nodePitch)
        assertEquals(0, h.state.tailRemainder)
        assertFalse(h.state.reduceBranches)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `just under grain crowded with remainder`() {
        val h = host()
        inspect(h, 3, 10)
        assertEquals(3, h.state.nodePitch)
        assertEquals(1, h.state.tailRemainder)
        assertTrue(h.state.reduceBranches)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `seven branches remainder echo`() {
        val h = host()
        inspect(h, 7, 25)
        assertEquals(3, h.state.nodePitch)
        assertEquals(4, h.state.tailRemainder)
        assertTrue(h.state.reduceBranches)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero length reports empty key`() {
        val h = host()
        inspect(h, 4, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.LENGTH_ZERO, h.state.reason)
        assertEquals("osmanthstep-length-zero", h.state.messageKey)
        assertEquals("osmanthstep-advice-set-length", h.state.adviceKey)
        assertEquals(0, h.state.nodePitch)
        assertEquals(0, h.state.tailRemainder)
        assertEquals(StepMark.LENGTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero branch count fails invalid`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("osmanthstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative branch fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 4, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 20)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries ready count only`() {
        val h = host()
        inspect(h, 4, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdedCount"])
    }

    @Test
    fun `crowded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, 4, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 20)
        inspect(h, 0, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.branchCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `ready branch with exact division leaves zero remainder`() {
        val h = host()
        inspect(h, 5, 30)
        assertEquals(6, h.state.nodePitch)
        assertEquals(0, h.state.tailRemainder)
        assertFalse(h.state.reduceBranches)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 20)
        inspect(h, 4, 10)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
