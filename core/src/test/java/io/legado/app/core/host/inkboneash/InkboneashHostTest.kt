package io.legado.app.core.host.inkboneash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨白状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkboneashHostTest {

    @Test
    fun `fresh host starts empty with zero cream and no yellowed`() {
        val h = InkboneashHost()
        assertEquals(InkboneashStage.Empty, h.stage)
        assertEquals(0f, h.state.cream, 1e-4f)
        assertFalse(h.state.yellowed)
    }

    @Test
    fun `set ash seeds condition and lands ready`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        assertEquals(InkboneashStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.ashRatio, 1e-4f)
    }

    @Test
    fun `standard ash and binder compute half cream without yellowed`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        // 0.5×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5，不判发黄。
        assertEquals(0.5f, h.state.cream, 1e-4f)
        assertFalse(h.state.yellowed)
        assertEquals(InkboneashStage.Ready, h.stage)
    }

    @Test
    fun `ash below zero clamps to zero and above one clamps to one`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(-0.2f))
        assertEquals(0f, h.state.spec.ashRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkboneashEvent.SetAsh(1.5f))
        assertEquals(1f, h.state.spec.ashRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `binder below zero clamps to zero and above one clamps to one`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(-0.2f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkboneashEvent.SetBinder(1.5f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `rich binder marks yellowed and degrades`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.9f))
        assertTrue(h.state.yellowed)
        assertEquals(1, h.stats.yellowedCount)
        assertEquals(InkboneashMark.YELLOWED, h.lastMark)
        assertEquals(InkboneashStage.Degraded, h.stage)
    }

    @Test
    fun `binder exactly three quarters does not yellow`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.75f))
        // 严格大于 0.75 才判发黄，临界值 0.75 不判。
        assertFalse(h.state.yellowed)
    }

    @Test
    fun `ash event reads back yellowed without double counting`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.9f))
        h.dispatch(InkboneashEvent.SetAsh(0.6f))
        assertTrue(h.state.yellowed)
        assertEquals(1, h.stats.yellowedCount)
        assertEquals(InkboneashMark.PLAIN, h.lastMark)
    }

    @Test
    fun `cream never exceeds one even at full ash and binder`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(1f))
        h.dispatch(InkboneashEvent.SetBinder(1f))
        assertEquals(1f, h.state.cream, 1e-4f)
        assertTrue(h.state.cream <= 1f)
    }

    @Test
    fun `repeating same ash and binder is idempotent`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkboneashMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.cream, 1e-4f)
    }

    @Test
    fun `set binder before ash is rejected and stays empty`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        assertEquals(InkboneashStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboneashMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan ash enters failed and later events are rejected`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(Float.NaN))
        assertEquals(InkboneashStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboneashMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite binder enters failed`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(Float.POSITIVE_INFINITY))
        assertEquals(InkboneashStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        h.dispatch(InkboneashEvent.Reset)
        assertEquals(InkboneashStage.Empty, h.stage)
        assertEquals(0f, h.state.cream, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(-0.2f))
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        assertEquals(InkboneashStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.ashRatio, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(0.5f))
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkboneashStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ash field`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(Float.NaN))
        assertTrue(h.reason!!.contains("骨灰"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkboneashHost()
        h.dispatch(InkboneashEvent.SetAsh(0.5f))
        h.dispatch(InkboneashEvent.SetBinder(Float.POSITIVE_INFINITY))
        h.dispatch(InkboneashEvent.Reset)
        assertEquals(InkboneashStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkboneashMark.PLAIN, h.lastMark)
    }
}
