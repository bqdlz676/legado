package io.legado.app.core.host.inkgallnut

import io.legado.app.core.host.inkgallnut.InkgallnutEvent
import io.legado.app.core.host.inkgallnut.InkgallnutHost
import io.legado.app.core.host.inkgallnut.InkgallnutMark
import io.legado.app.core.host.inkgallnut.InkgallnutStage
import io.legado.app.core.host.inkgallnut.InkgallnutStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五倍子墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgallnutHostTest {

    @Test
    fun `fresh host starts empty with zero blackness and no reddish`() {
        val h = InkgallnutHost()
        assertEquals(InkgallnutStage.Empty, h.stage)
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertFalse(h.state.reddish)
    }

    @Test
    fun `set gallnut seeds condition and leaves host non empty`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        assertTrue(h.stage != InkgallnutStage.Empty)
        assertEquals(30f, h.state.spec.gallNutG, 1e-4f)
    }

    @Test
    fun `full gallnut and iron reach full blackness`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(60f))
        h.dispatch(InkgallnutEvent.SetIron(1f))
        assertEquals(1f, h.state.blackness, 1e-4f)
        assertFalse(h.state.reddish)
        assertEquals(InkgallnutStage.Ready, h.stage)
    }

    @Test
    fun `blackness blends gallnut and iron parts`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(0.5f))
        // 30/60×0.5 + 0.5×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.blackness, 1e-4f)
    }

    @Test
    fun `gallnut below zero clamps to zero and counts clamped`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(-5f))
        assertEquals(0f, h.state.spec.gallNutG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkgallnutMark.CLAMPED, h.lastMark)
        assertEquals(InkgallnutStage.Degraded, h.stage)
    }

    @Test
    fun `gallnut above sixty clamps to sixty`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(70f))
        assertEquals(60f, h.state.spec.gallNutG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `iron below zero clamps to zero`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironSaltRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkgallnutMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `iron above one clamps to one`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(1.3f))
        assertEquals(1f, h.state.spec.ironSaltRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high iron with sparse gallnut is flagged reddish`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(10f))
        h.dispatch(InkgallnutEvent.SetIron(0.9f))
        assertTrue(h.state.reddish)
        assertEquals(1, h.stats.reddishCount)
        assertEquals(InkgallnutMark.REDDISH, h.lastMark)
        assertEquals(InkgallnutStage.Degraded, h.stage)
    }

    @Test
    fun `iron exactly eighty five does not go reddish`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(10f))
        h.dispatch(InkgallnutEvent.SetIron(0.85f))
        assertFalse(h.state.reddish)
        assertEquals(0, h.stats.reddishCount)
    }

    @Test
    fun `rich gallnut blocks reddish even at high iron`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(20f))
        h.dispatch(InkgallnutEvent.SetIron(0.86f))
        assertFalse(h.state.reddish)
        assertEquals(0, h.stats.reddishCount)
    }

    @Test
    fun `repeating same gallnut and iron is idempotent`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(0.5f))
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkgallnutMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `iron before gallnut is rejected and stays empty`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetIron(0.5f))
        assertEquals(InkgallnutStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgallnutMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gallnut enters failed and later events are rejected`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetGallnut(Float.NaN))
        assertEquals(InkgallnutStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkgallnutEvent.SetIron(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgallnutMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite iron enters failed`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(InkgallnutStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(0.5f))
        h.dispatch(InkgallnutEvent.Reset)
        assertEquals(InkgallnutStage.Empty, h.stage)
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(70f))
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        assertEquals(InkgallnutStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(70f))
        h.dispatch(InkgallnutEvent.SetIron(0.9f))
        h.dispatch(InkgallnutEvent.SetIron(0.9f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 70、0.9 均未越界，无钳制 → clampedCount=0
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["reddishCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkgallnutStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names gallnut field`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(Float.NaN))
        assertTrue(h.reason!!.contains("倍子"))
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(30f))
        h.dispatch(InkgallnutEvent.SetIron(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("铁盐"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgallnutHost()
        h.dispatch(InkgallnutEvent.SetGallnut(Float.NaN))
        h.dispatch(InkgallnutEvent.Reset)
        assertEquals(InkgallnutStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkgallnutMark.PLAIN, h.lastMark)
    }
}
