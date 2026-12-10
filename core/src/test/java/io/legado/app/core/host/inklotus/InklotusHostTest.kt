package io.legado.app.core.host.inklotus

import io.legado.app.core.host.inklotus.InklotusEvent
import io.legado.app.core.host.inklotus.InklotusHost
import io.legado.app.core.host.inklotus.InklotusMark
import io.legado.app.core.host.inklotus.InklotusStage
import io.legado.app.core.host.inklotus.InklotusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨荷状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InklotusHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InklotusHost()
        assertEquals(InklotusStage.Empty, h.stage)
        assertEquals(0f, h.state.layering, 1e-4f)
        assertFalse(h.state.mushy)
    }

    @Test
    fun `nine layers and full lightness yields ready layering one`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(9))
        h.dispatch(InklotusEvent.SetLightness(1f))
        assertEquals(InklotusStage.Ready, h.stage)
        assertEquals(1.0f, h.state.layering, 1e-4f)
        assertFalse(h.state.mushy)
    }

    @Test
    fun `single layer with no lightness is mushy and degrades`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(1))
        h.dispatch(InklotusEvent.SetLightness(0f))
        assertTrue(h.state.mushy)
        assertEquals(1, h.stats.mushyCount)
        // SetLightness(0) 与当前规格完全相同判幂等早退，lastMark=IDEMPOTENT（Host.kt:159），覆盖前置 MUSHY
        assertEquals(InklotusMark.IDEMPOTENT, h.lastMark)
        assertEquals(InklotusStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing either setter while mushy does not double count`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(1))
        h.dispatch(InklotusEvent.SetLightness(0.2f))
        assertEquals(1, h.stats.mushyCount)
        // 同态再发层数与墨淡：糊片仍成立，边沿不再累计，计数不再增加。
        h.dispatch(InklotusEvent.SetLayers(2))
        h.dispatch(InklotusEvent.SetLightness(0.25f))
        assertTrue(h.state.mushy)
        assertEquals(1, h.stats.mushyCount)
    }

    @Test
    fun `layers below min and above max are clamped and degraded`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(0))
        assertEquals(1, h.state.spec.petalLayers)
        h.dispatch(InklotusEvent.SetLayers(10))
        assertEquals(9, h.state.spec.petalLayers)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InklotusStage.Degraded, h.stage)
    }

    @Test
    fun `lightness below min and above max are clamped and degraded`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(9))
        h.dispatch(InklotusEvent.SetLightness(-0.2f))
        assertEquals(0f, h.state.spec.inkLightness, 1e-4f)
        h.dispatch(InklotusEvent.SetLightness(1.2f))
        assertEquals(1f, h.state.spec.inkLightness, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InklotusStage.Degraded, h.stage)
    }

    @Test
    fun `mushy boundary excludes exactly zero two five layering`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(1))
        h.dispatch(InklotusEvent.SetLightness(0.5741f))
        assertEquals(0.25f, h.state.layering, 1e-3f)
        assertFalse(h.state.mushy)
    }

    @Test
    fun `low layering below boundary stays mushy`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(1))
        h.dispatch(InklotusEvent.SetLightness(0.5f))
        assertTrue(h.state.mushy)
    }

    @Test
    fun `repeated identical layers is idempotent`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(9))
        h.dispatch(InklotusEvent.SetLightness(1f))
        h.dispatch(InklotusEvent.SetLayers(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InklotusMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical lightness is idempotent`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(9))
        h.dispatch(InklotusEvent.SetLightness(1f))
        h.dispatch(InklotusEvent.SetLightness(1f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InklotusMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting lightness before layers stays empty`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLightness(1f))
        assertEquals(InklotusStage.Empty, h.stage)
        assertEquals(1f, h.state.spec.inkLightness, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(9))
        h.dispatch(InklotusEvent.SetLightness(1f))
        h.dispatch(InklotusEvent.Reset)
        assertEquals(InklotusStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite lightness enters failed and later events are rejected`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLightness(Float.NaN))
        assertEquals(InklotusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InklotusEvent.SetLayers(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklotusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite lightness enters failed`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLightness(Float.POSITIVE_INFINITY))
        assertEquals(InklotusStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLayers(10))
        h.dispatch(InklotusEvent.SetLightness(1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InklotusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names lightness field`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLightness(Float.NaN))
        assertTrue(h.reason!!.contains("墨淡"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InklotusHost()
        h.dispatch(InklotusEvent.SetLightness(Float.POSITIVE_INFINITY))
        h.dispatch(InklotusEvent.Reset)
        assertEquals(InklotusStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InklotusMark.PLAIN, h.lastMark)
    }
}
