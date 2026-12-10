package io.legado.app.core.host.shelfplatband

import io.legado.app.core.host.shelfplatband.ShelfplatbandEvent
import io.legado.app.core.host.shelfplatband.ShelfplatbandHost
import io.legado.app.core.host.shelfplatband.ShelfplatbandMark
import io.legado.app.core.host.shelfplatband.ShelfplatbandStage
import io.legado.app.core.host.shelfplatband.ShelfplatbandStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 平板带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfplatbandHostTest {

    @Test
    fun `fresh host starts empty with zero division and no skew`() {
        val h = ShelfplatbandHost()
        assertEquals(ShelfplatbandStage.Empty, h.stage)
        assertEquals(0f, h.state.division, 1e-4f)
        assertFalse(h.state.skewed)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        assertTrue(h.stage != ShelfplatbandStage.Empty)
        assertEquals(100f, h.state.spec.bandWidthMm, 1e-4f)
    }

    @Test
    fun `full width and three layers land ready without skew`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(200f))
        h.dispatch(ShelfplatbandEvent.SetLayers(3))
        // 200/200×0.6 + 3/5×0.4 = 0.6 + 0.24 = 0.84，层级 3 不判偏斜。
        assertEquals(0.84f, h.state.division, 1e-4f)
        assertFalse(h.state.skewed)
        assertEquals(ShelfplatbandStage.Ready, h.stage)
    }

    @Test
    fun `division blends width and layer parts`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(3))
        // 100/200×0.6 + 3/5×0.4 = 0.3 + 0.24 = 0.54。
        assertEquals(0.54f, h.state.division, 1e-4f)
    }

    @Test
    fun `width below ten clamps to ten and counts clamped`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(-5f))
        assertEquals(10f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfplatbandMark.CLAMPED, h.lastMark)
        assertEquals(ShelfplatbandStage.Degraded, h.stage)
    }

    @Test
    fun `width above two hundred clamps to two hundred`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(260f))
        assertEquals(200f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `layers below one clamps to one`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(0))
        assertEquals(1, h.state.spec.mouldingLayers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfplatbandMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `layers above five clamps to five`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(9))
        assertEquals(5, h.state.spec.mouldingLayers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `layers over three are flagged skewed`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(4))
        assertTrue(h.state.skewed)
        assertEquals(1, h.stats.skewedCount)
        assertEquals(ShelfplatbandMark.SKEWED, h.lastMark)
        assertEquals(ShelfplatbandStage.Degraded, h.stage)
    }

    @Test
    fun `layers exactly three do not skew`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(3))
        assertFalse(h.state.skewed)
        assertEquals(0, h.stats.skewedCount)
    }

    @Test
    fun `layers four just over three skew`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(4))
        assertTrue(h.state.skewed)
        assertEquals(1, h.stats.skewedCount)
    }

    @Test
    fun `repeating same width and layers is idempotent`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(2))
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(2))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfplatbandMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.46f, h.state.division, 1e-4f)
    }

    @Test
    fun `layers before width are rejected and stay empty`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetLayers(2))
        assertEquals(ShelfplatbandStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfplatbandMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetWidth(Float.NaN))
        assertEquals(ShelfplatbandStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfplatbandEvent.SetLayers(2))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfplatbandMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite width enters failed`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetWidth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfplatbandStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(2))
        h.dispatch(ShelfplatbandEvent.Reset)
        assertEquals(ShelfplatbandStage.Empty, h.stage)
        assertEquals(0f, h.state.division, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(260f))
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        assertEquals(ShelfplatbandStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(260f))
        h.dispatch(ShelfplatbandEvent.SetLayers(4))
        h.dispatch(ShelfplatbandEvent.SetLayers(4))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["skewedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfplatbandStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：带宽等于下限 10mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(10f))
        assertEquals(10f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(ShelfplatbandMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：层级等于上限 5 不钳制，回读层级，不计 clamped。
    @Test
    fun `layers equal upper bound clamps neither`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(5))
        assertEquals(5, h.state.spec.mouldingLayers)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated width event does not re-count skewed`() {
        val h = ShelfplatbandHost()
        h.dispatch(ShelfplatbandEvent.SetWidth(100f))
        h.dispatch(ShelfplatbandEvent.SetLayers(4))
        assertTrue(h.state.skewed)
        assertEquals(1, h.stats.skewedCount)
        h.dispatch(ShelfplatbandEvent.SetWidth(110f))
        assertTrue(h.state.skewed)
        assertEquals(1, h.stats.skewedCount)
    }
}
