package io.legado.app.core.host.shelfcolophon

import io.legado.app.core.host.shelfcolophon.ShelfcolophonEvent
import io.legado.app.core.host.shelfcolophon.ShelfcolophonHost
import io.legado.app.core.host.shelfcolophon.ShelfcolophonMark
import io.legado.app.core.host.shelfcolophon.ShelfcolophonStage
import io.legado.app.core.host.shelfcolophon.ShelfcolophonStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架题签状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcolophonHostTest {

    @Test
    fun `fresh host starts empty with zero legibility and not crowded`() {
        val h = ShelfcolophonHost()
        assertEquals(ShelfcolophonStage.Empty, h.stage)
        assertEquals(0f, h.state.legibility, 1e-4f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(60f))
        assertTrue(h.stage != ShelfcolophonStage.Empty)
        assertEquals(60f, h.state.spec.labelWidthMm, 1e-4f)
    }

    @Test
    fun `medium width and half density compute point five legibility without crowd`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(60f))
        h.dispatch(ShelfcolophonEvent.SetDensity(0.5f))
        // 60/120×0.5 + (1−0.5)×0.5 = 0.25 + 0.25 = 0.5，不判拥挤。
        assertEquals(0.5f, h.state.legibility, 1e-4f)
        assertFalse(h.state.crowded)
        assertEquals(ShelfcolophonStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `narrow dense colophon is crowded and degrades`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(20f))
        h.dispatch(ShelfcolophonEvent.SetDensity(1f))
        // 20/120×0.5 + 0×0.5 ≈ 0.0833，辨识度低于 0.3 判拥挤。
        assertTrue(h.state.crowded)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(ShelfcolophonMark.CROWDED, h.lastMark)
        assertEquals(ShelfcolophonStage.Degraded, h.stage)
    }

    @Test
    fun `legibility exactly point three does not crowd`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(72f))
        h.dispatch(ShelfcolophonEvent.SetDensity(1f))
        // 72/120×0.5 = 0.3，严格小于才拥挤，闸门等号不成立。
        assertEquals(0.3f, h.state.legibility, 1e-4f)
        assertFalse(h.state.crowded)
        assertEquals(ShelfcolophonStage.Ready, h.stage)
    }

    @Test
    fun `width below twenty clamps to twenty and counts clamped`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(-10f))
        assertEquals(20f, h.state.spec.labelWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcolophonMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcolophonStage.Degraded, h.stage)
    }

    @Test
    fun `width above one twenty clamps to one twenty`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(150f))
        assertEquals(120f, h.state.spec.labelWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density below zero clamps to zero`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(60f))
        h.dispatch(ShelfcolophonEvent.SetDensity(-0.3f))
        assertEquals(0f, h.state.spec.glyphDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcolophonMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `density above one clamps to one`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(120f))
        h.dispatch(ShelfcolophonEvent.SetDensity(1.5f))
        assertEquals(1f, h.state.spec.glyphDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same width and density is idempotent`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(60f))
        h.dispatch(ShelfcolophonEvent.SetDensity(0.5f))
        h.dispatch(ShelfcolophonEvent.SetWidth(60f))
        h.dispatch(ShelfcolophonEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcolophonMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.legibility, 1e-4f)
    }

    @Test
    fun `density before width is rejected and stays empty`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetDensity(0.5f))
        assertEquals(ShelfcolophonStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcolophonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(Float.NaN))
        assertEquals(ShelfcolophonStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcolophonEvent.SetDensity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcolophonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(60f))
        h.dispatch(ShelfcolophonEvent.SetDensity(0.5f))
        h.dispatch(ShelfcolophonEvent.Reset)
        assertEquals(ShelfcolophonStage.Empty, h.stage)
        assertEquals(0f, h.state.legibility, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(-10f))
        h.dispatch(ShelfcolophonEvent.SetWidth(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcolophonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：签宽等于下限 20mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(20f))
        assertEquals(20f, h.state.spec.labelWidthMm, 1e-4f)
        assertEquals(ShelfcolophonMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：墨密等于上限 1 不钳制，不计 clamped。
    @Test
    fun `density equal upper bound clamps neither`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(120f))
        h.dispatch(ShelfcolophonEvent.SetDensity(1f))
        assertEquals(1f, h.state.spec.glyphDensity, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `second width dispatch does not double count crowded`() {
        val h = ShelfcolophonHost()
        h.dispatch(ShelfcolophonEvent.SetWidth(20f))
        h.dispatch(ShelfcolophonEvent.SetDensity(1f))
        assertEquals(1, h.stats.crowdedCount)
        h.dispatch(ShelfcolophonEvent.SetWidth(30f))
        assertEquals(1, h.stats.crowdedCount)
    }
}
