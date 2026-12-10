package io.legado.app.core.host.inkpounce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨扑粉状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpounceHostTest {

    @Test
    fun `fresh host starts empty with zero evenness and no clump`() {
        val h = InkpounceHost()
        assertEquals(InkpounceStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-4f)
        assertFalse(h.state.clumped)
    }

    @Test
    fun `set powder seeds condition and lands ready`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        assertEquals(InkpounceStage.Ready, h.stage)
        assertEquals(20f, h.state.spec.sootPowderG, 1e-4f)
    }

    @Test
    fun `standard powder and mesh compute half evenness without clump`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(200))
        // 20/40×0.4 + 200/400×0.6 = 0.2 + 0.3 = 0.5，目数 200 不结块。
        assertEquals(0.5f, h.state.evenness, 1e-4f)
        assertFalse(h.state.clumped)
        assertEquals(InkpounceStage.Ready, h.stage)
    }

    @Test
    fun `powder below zero clamps to zero and above forty clamps to forty`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(-5f))
        assertEquals(0f, h.state.spec.sootPowderG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkpounceEvent.SetPowder(80f))
        assertEquals(40f, h.state.spec.sootPowderG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `mesh below forty clamps to forty and above four hundred clamps to four hundred`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(10))
        assertEquals(40, h.state.spec.meshCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkpounceEvent.SetMesh(800))
        assertEquals(400, h.state.spec.meshCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low mesh marks clumped and degrades`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(40))
        // 目数 40 < 80，判结块。
        assertTrue(h.state.clumped)
        assertEquals(1, h.stats.clumpedCount)
        assertEquals(InkpounceMark.CLUMPED, h.lastMark)
        assertEquals(InkpounceStage.Degraded, h.stage)
    }

    @Test
    fun `mesh below eighty clumps but mesh eighty does not`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(79))
        assertTrue(h.state.clumped)
        h.dispatch(InkpounceEvent.SetMesh(80))
        assertFalse(h.state.clumped)
        assertEquals(1, h.stats.clumpedCount)
    }

    @Test
    fun `clamped low mesh still clumps after clamp`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(30))
        // 30 钳到 40，40 仍低于 80，照样判结块。
        assertEquals(40, h.state.spec.meshCount)
        assertTrue(h.state.clumped)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.clumpedCount)
    }

    @Test
    fun `high mesh does not clump`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(200))
        assertFalse(h.state.clumped)
        assertEquals(InkpounceMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max powder and mesh yield full evenness`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(40f))
        h.dispatch(InkpounceEvent.SetMesh(400))
        assertEquals(1f, h.state.evenness, 1e-4f)
        assertFalse(h.state.clumped)
    }

    @Test
    fun `repeating same powder and mesh is idempotent`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(200))
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(200))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkpounceMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.evenness, 1e-4f)
    }

    @Test
    fun `set mesh before powder is rejected and stays empty`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetMesh(200))
        assertEquals(InkpounceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpounceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite powder enters failed and later events are rejected`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(Float.POSITIVE_INFINITY))
        assertEquals(InkpounceStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkpounceEvent.SetMesh(200))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpounceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan powder enters failed`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(Float.NaN))
        assertEquals(InkpounceStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(20f))
        h.dispatch(InkpounceEvent.SetMesh(200))
        h.dispatch(InkpounceEvent.Reset)
        assertEquals(InkpounceStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(-5f))
        h.dispatch(InkpounceEvent.SetPowder(20f))
        assertEquals(InkpounceStage.Degraded, h.stage)
        assertEquals(20f, h.state.spec.sootPowderG, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(-5f))
        h.dispatch(InkpounceEvent.SetPowder(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkpounceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names powder field`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(Float.NaN))
        assertTrue(h.reason!!.contains("粉量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpounceHost()
        h.dispatch(InkpounceEvent.SetPowder(Float.POSITIVE_INFINITY))
        h.dispatch(InkpounceEvent.Reset)
        assertEquals(InkpounceStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpounceMark.PLAIN, h.lastMark)
    }
}
