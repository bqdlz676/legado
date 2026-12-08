package io.legado.app.core.host.shelfhip

import io.legado.app.core.host.shelfhip.ShelfhipEvent
import io.legado.app.core.host.shelfhip.ShelfhipHost
import io.legado.app.core.host.shelfhip.ShelfhipMark
import io.legado.app.core.host.shelfhip.ShelfhipStage
import io.legado.app.core.host.shelfhip.ShelfhipStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架脊木状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfhipHostTest {

    @Test
    fun `fresh host starts empty with zero resist and not segmented`() {
        val h = ShelfhipHost()
        assertEquals(ShelfhipStage.Empty, h.stage)
        assertEquals(0f, h.state.bendResist, 1e-4f)
        assertFalse(h.state.needsSegment)
    }

    @Test
    fun `set thickness seeds condition and leaves host non empty`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        assertTrue(h.stage != ShelfhipStage.Empty)
        assertEquals(50f, h.state.spec.hipThicknessMm, 1e-4f)
    }

    @Test
    fun `thickest shortest timber computes high resist without segment`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        // 1×0.6 + (1−1/6)×0.4 = 0.6 + 0.3333 = 0.9333，不判分段。
        assertEquals(0.9333f, h.state.bendResist, 1e-3f)
        assertFalse(h.state.needsSegment)
        assertEquals(ShelfhipStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `thinnest longest timber resists poorly and segments`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(8f))
        h.dispatch(ShelfhipEvent.SetLength(3600f))
        // 8/50×0.6 + 0 = 0.096 < 0.35，判需分段。
        assertTrue(h.state.needsSegment)
        assertEquals(1, h.stats.segmentCount)
        assertEquals(ShelfhipMark.NEEDS_SEGMENT, h.lastMark)
        assertEquals(ShelfhipStage.Degraded, h.stage)
        assertEquals(0.096f, h.state.bendResist, 1e-3f)
    }

    @Test
    fun `thinnest but short timber stays above segment gate`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(8f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        // 0.096 + 0.3333 = 0.4293 ≥ 0.35，不判分段。
        assertFalse(h.state.needsSegment)
        assertEquals(0.4293f, h.state.bendResist, 1e-3f)
    }

    @Test
    fun `resist just above gate does not segment`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(29.17f))
        h.dispatch(ShelfhipEvent.SetLength(3600f))
        assertFalse(h.state.needsSegment)
    }

    @Test
    fun `resist just below gate segments`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(29.16f))
        h.dispatch(ShelfhipEvent.SetLength(3600f))
        assertTrue(h.state.needsSegment)
        assertEquals(1, h.stats.segmentCount)
    }

    @Test
    fun `thickness below eight clamps to eight`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(0f))
        assertEquals(8f, h.state.spec.hipThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfhipMark.CLAMPED, h.lastMark)
        assertEquals(ShelfhipStage.Degraded, h.stage)
    }

    @Test
    fun `thickness above fifty clamps to fifty`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(60f))
        assertEquals(50f, h.state.spec.hipThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `length below six hundred clamps to six hundred`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(100f))
        assertEquals(600f, h.state.spec.totalLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `length above thirty six hundred clamps to thirty six hundred`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(5000f))
        assertEquals(3600f, h.state.spec.totalLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same thickness and length is idempotent`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfhipMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.9333f, h.state.bendResist, 1e-3f)
    }

    @Test
    fun `length before thickness is rejected and stays empty`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetLength(600f))
        assertEquals(ShelfhipStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhipMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite thickness enters failed and later events are rejected`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(Float.NaN))
        assertEquals(ShelfhipStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfhipEvent.SetLength(600f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhipMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite length enters failed`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(Float.POSITIVE_INFINITY))
        assertEquals(ShelfhipStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        h.dispatch(ShelfhipEvent.Reset)
        assertEquals(ShelfhipStage.Empty, h.stage)
        assertEquals(0f, h.state.bendResist, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(0f))
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        assertEquals(ShelfhipStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(60f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        h.dispatch(ShelfhipEvent.SetLength(600f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfhipStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：脊木厚等于下限 8mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `thickness equal lower bound clamps neither`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(8f))
        assertEquals(8f, h.state.spec.hipThicknessMm, 1e-4f)
        assertEquals(ShelfhipMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：全长等于上限 3600mm 不钳制，不计 clamped。
    @Test
    fun `length equal upper bound clamps neither`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(50f))
        h.dispatch(ShelfhipEvent.SetLength(3600f))
        assertEquals(3600f, h.state.spec.totalLengthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining segment on thickness event does not increment count again`() {
        val h = ShelfhipHost()
        h.dispatch(ShelfhipEvent.SetThickness(8f))
        h.dispatch(ShelfhipEvent.SetLength(3600f))
        assertEquals(1, h.stats.segmentCount)
        h.dispatch(ShelfhipEvent.SetThickness(10f))
        assertEquals(1, h.stats.segmentCount)
        assertTrue(h.state.needsSegment)
    }
}
