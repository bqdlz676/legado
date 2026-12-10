package io.legado.app.core.host.shelfnecking

import io.legado.app.core.host.shelfnecking.ShelfneckingEvent
import io.legado.app.core.host.shelfnecking.ShelfneckingHost
import io.legado.app.core.host.shelfnecking.ShelfneckingMark
import io.legado.app.core.host.shelfnecking.ShelfneckingStage
import io.legado.app.core.host.shelfnecking.ShelfneckingStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架柱颈箍状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfneckingHostTest {

    @Test
    fun `fresh host starts empty with zero taper and no slip`() {
        val h = ShelfneckingHost()
        assertEquals(ShelfneckingStage.Empty, h.stage)
        assertEquals(0f, h.state.taper, 1e-4f)
        assertFalse(h.state.slipped)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        assertTrue(h.stage != ShelfneckingStage.Empty)
        assertEquals(40f, h.state.spec.neckHeightMm, 1e-4f)
    }

    @Test
    fun `full height and full bands reach full taper without slip`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(120f))
        h.dispatch(ShelfneckingEvent.SetBands(6))
        // 120/120×0.6 + 6/6×0.4 = 0.6 + 0.4 = 1.0，不判脱箍。
        assertEquals(1f, h.state.taper, 1e-4f)
        assertFalse(h.state.slipped)
        assertEquals(ShelfneckingStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `short neck is flagged slipped`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(15f))
        h.dispatch(ShelfneckingEvent.SetBands(3))
        // 15/120×0.6 + 3/6×0.4 = 0.075 + 0.2 = 0.275；15 < 20 判脱箍。
        assertEquals(0.275f, h.state.taper, 1e-3f)
        assertTrue(h.state.slipped)
        // SetHeight 与 SetBands 两条事件都落 slipped 分支，各计一次脱箍，累计 2。
        assertEquals(2, h.stats.slippedCount)
        assertEquals(ShelfneckingMark.SLIPPED, h.lastMark)
        assertEquals(ShelfneckingStage.Degraded, h.stage)
    }

    @Test
    fun `height exactly twenty does not slip`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(20f))
        h.dispatch(ShelfneckingEvent.SetBands(3))
        // 20/120×0.6 + 3/6×0.4 = 0.1 + 0.2 = 0.3；闸门严格小于，等号不成立。
        assertEquals(0.3f, h.state.taper, 1e-3f)
        assertFalse(h.state.slipped)
    }

    @Test
    fun `height below eight clamps to eight and counts clamped`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(-5f))
        assertEquals(8f, h.state.spec.neckHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfneckingMark.CLAMPED, h.lastMark)
        assertEquals(ShelfneckingStage.Degraded, h.stage)
    }

    @Test
    fun `height above one hundred twenty clamps to one hundred twenty`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(150f))
        assertEquals(120f, h.state.spec.neckHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bands below one clamps to one`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        h.dispatch(ShelfneckingEvent.SetBands(0))
        assertEquals(1, h.state.spec.bandCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfneckingMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `bands above six clamps to six`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        h.dispatch(ShelfneckingEvent.SetBands(9))
        assertEquals(6, h.state.spec.bandCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same height and bands is idempotent`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        h.dispatch(ShelfneckingEvent.SetBands(3))
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        h.dispatch(ShelfneckingEvent.SetBands(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfneckingMark.IDEMPOTENT, h.lastMark)
        // 40/120×0.6 + 3/6×0.4 = 0.2 + 0.2 = 0.4。
        assertEquals(0.4f, h.state.taper, 1e-3f)
    }

    @Test
    fun `bands before height is rejected and stays empty`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetBands(3))
        assertEquals(ShelfneckingStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfneckingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        h.dispatch(ShelfneckingEvent.SetHeight(Float.NaN))
        assertEquals(ShelfneckingStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfneckingEvent.SetHeight(80f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfneckingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite height enters failed`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfneckingStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(120f))
        h.dispatch(ShelfneckingEvent.SetBands(6))
        h.dispatch(ShelfneckingEvent.Reset)
        assertEquals(ShelfneckingStage.Empty, h.stage)
        assertEquals(0f, h.state.taper, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(-5f))
        h.dispatch(ShelfneckingEvent.SetHeight(120f))
        assertEquals(ShelfneckingStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(-5f))
        h.dispatch(ShelfneckingEvent.SetBands(3))
        h.dispatch(ShelfneckingEvent.SetBands(3))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfneckingStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：颈高等于下限 8mm 不钳制，回读规格值，不计 clamped（脱箍标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(8f))
        assertEquals(8f, h.state.spec.neckHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：箍数等于上限 6 不钳制，回读箍数，不计 clamped。
    @Test
    fun `bands equal upper bound clamps neither`() {
        val h = ShelfneckingHost()
        h.dispatch(ShelfneckingEvent.SetHeight(40f))
        h.dispatch(ShelfneckingEvent.SetBands(6))
        assertEquals(6, h.state.spec.bandCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
