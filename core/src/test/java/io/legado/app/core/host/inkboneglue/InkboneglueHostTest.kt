package io.legado.app.core.host.inkboneglue

import io.legado.app.core.host.inkboneglue.InkboneglueEvent
import io.legado.app.core.host.inkboneglue.InkboneglueHost
import io.legado.app.core.host.inkboneglue.InkboneglueMark
import io.legado.app.core.host.inkboneglue.InkboneglueStage
import io.legado.app.core.host.inkboneglue.InkboneglueStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨胶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkboneglueHostTest {

    @Test
    fun `fresh host starts empty with zero tack and not gelled`() {
        val h = InkboneglueHost()
        assertEquals(InkboneglueStage.Empty, h.stage)
        assertEquals(0f, h.state.tack, 1e-6f)
        assertFalse(h.state.gelled)
    }

    @Test
    fun `set glue lands ready with configured glue parts`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        assertEquals(InkboneglueStage.Ready, h.stage)
        assertEquals(10, h.state.spec.glueParts)
    }

    @Test
    fun `full glue and no water computes full tack`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(20))
        h.dispatch(InkboneglueEvent.SetWater(0f))
        assertEquals(1f, h.state.tack, 1e-6f)
        assertEquals(InkboneglueStage.Ready, h.stage)
    }

    @Test
    fun `zero glue and full water computes zero tack`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(0))
        h.dispatch(InkboneglueEvent.SetWater(1f))
        assertEquals(0f, h.state.tack, 1e-6f)
    }

    @Test
    fun `mid values compute half tack`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        h.dispatch(InkboneglueEvent.SetWater(0.5f))
        assertEquals(0.5f, h.state.tack, 1e-6f)
    }

    @Test
    fun `glue below zero and above twenty both clamp`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(-3))
        assertEquals(0, h.state.spec.glueParts)
        h.dispatch(InkboneglueEvent.SetGlue(26))
        assertEquals(20, h.state.spec.glueParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkboneglueStage.Degraded, h.stage)
    }

    @Test
    fun `water below zero and above one both clamp`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        h.dispatch(InkboneglueEvent.SetWater(-0.2f))
        assertEquals(0f, h.state.spec.waterRatio, 1e-6f)
        h.dispatch(InkboneglueEvent.SetWater(1.3f))
        assertEquals(1f, h.state.spec.waterRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy water marks gelled and counts`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        h.dispatch(InkboneglueEvent.SetWater(0.9f))
        assertTrue(h.state.gelled)
        assertEquals(1, h.stats.gelledCount)
        assertEquals(InkboneglueStage.Degraded, h.stage)
        assertEquals(InkboneglueMark.GELLED, h.lastMark)
    }

    @Test
    fun `water at eighty stays not gelled`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        h.dispatch(InkboneglueEvent.SetWater(0.8f))
        assertFalse(h.state.gelled)
        assertEquals(0, h.stats.gelledCount)
    }

    @Test
    fun `repeated same glue is idempotent and state unchanged`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        val before = h.state.tack
        h.dispatch(InkboneglueEvent.SetGlue(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkboneglueMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.tack, 1e-6f)
        assertEquals(10, h.state.spec.glueParts)
    }

    @Test
    fun `repeated same water is idempotent`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(10))
        h.dispatch(InkboneglueEvent.SetWater(0.5f))
        h.dispatch(InkboneglueEvent.SetWater(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.waterRatio, 1e-6f)
    }

    @Test
    fun `water before glue is rejected and stays empty`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetWater(0.3f))
        assertEquals(InkboneglueStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboneglueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan water fails the host`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetWater(Float.NaN))
        assertEquals(InkboneglueStage.Failed, h.stage)
        assertEquals(InkboneglueMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite water fails the host`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetWater(Float.POSITIVE_INFINITY))
        assertEquals(InkboneglueStage.Failed, h.stage)
        assertEquals(InkboneglueMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetWater(Float.NaN))
        h.dispatch(InkboneglueEvent.SetGlue(5))
        assertEquals(InkboneglueStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboneglueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(-3))
        h.dispatch(InkboneglueEvent.SetWater(1.3f))
        h.dispatch(InkboneglueEvent.Reset)
        assertEquals(InkboneglueStage.Empty, h.stage)
        assertEquals(0, h.state.spec.glueParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetGlue(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkboneglueStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names water field`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetWater(Float.NaN))
        assertTrue(h.reason!!.contains("水比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkboneglueHost()
        h.dispatch(InkboneglueEvent.SetWater(Float.POSITIVE_INFINITY))
        h.dispatch(InkboneglueEvent.Reset)
        assertEquals(InkboneglueStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkboneglueMark.PLAIN, h.lastMark)
    }
}
