package io.legado.app.core.host.shelfcarrel

import io.legado.app.core.host.shelfcarrel.ShelfcarrelEvent
import io.legado.app.core.host.shelfcarrel.ShelfcarrelHost
import io.legado.app.core.host.shelfcarrel.ShelfcarrelMark
import io.legado.app.core.host.shelfcarrel.ShelfcarrelStage
import io.legado.app.core.host.shelfcarrel.ShelfcarrelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架阅览格状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcarrelHostTest {

    @Test
    fun `fresh host starts empty with zero usable and not too narrow`() {
        val h = ShelfcarrelHost()
        assertEquals(ShelfcarrelStage.Empty, h.stage)
        assertEquals(0f, h.state.usable, 1e-4f)
        assertFalse(h.state.tooNarrow)
        assertEquals(600f, h.state.spec.cellWidthDp, 1e-4f)
        assertEquals(350f, h.state.spec.deskDepthDp, 1e-4f)
    }

    @Test
    fun `set cell seeds condition and lands ready`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        assertEquals(ShelfcarrelStage.Ready, h.stage)
        assertEquals(900f, h.state.spec.cellWidthDp, 1e-4f)
        assertEquals(0.8f, h.state.usable, 1e-4f)
    }

    @Test
    fun `cell below six hundred clamps and counts clamped`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(120f))
        assertEquals(600f, h.state.spec.cellWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcarrelStage.Degraded, h.stage)
        assertEquals(ShelfcarrelMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `cell above sixteen hundred clamps to sixteen hundred`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(2000f))
        assertEquals(1600f, h.state.spec.cellWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `desk below three fifty clamps and counts clamped`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        h.dispatch(ShelfcarrelEvent.SetDesk(100f))
        assertEquals(350f, h.state.spec.deskDepthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `desk above nine hundred clamps to nine hundred`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        h.dispatch(ShelfcarrelEvent.SetDesk(1200f))
        assertEquals(900f, h.state.spec.deskDepthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `desk before cell known is rejected and stays empty`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetDesk(700f))
        assertEquals(ShelfcarrelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcarrelMark.REJECTED, h.lastMark)
        assertEquals(350f, h.state.spec.deskDepthDp, 1e-4f)
    }

    @Test
    fun `repeating same cell and desk is idempotent and keeps state`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        h.dispatch(ShelfcarrelEvent.SetDesk(700f))
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        h.dispatch(ShelfcarrelEvent.SetDesk(700f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcarrelMark.IDEMPOTENT, h.lastMark)
        assertEquals(700f, h.state.spec.deskDepthDp, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(120f))
        h.dispatch(ShelfcarrelEvent.SetCell(120f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `worst clamped case still above narrow threshold and not too narrow`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(600f))
        h.dispatch(ShelfcarrelEvent.SetDesk(350f))
        assertEquals(0.6f, h.state.usable, 1e-4f)
        assertFalse(h.state.tooNarrow)
        assertEquals(0, h.stats.tooNarrowCount)
    }

    @Test
    fun `non finite cell enters failed and later events are rejected`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(Float.POSITIVE_INFINITY))
        assertEquals(ShelfcarrelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcarrelEvent.SetDesk(700f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcarrelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite desk enters failed`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        h.dispatch(ShelfcarrelEvent.SetDesk(Float.NaN))
        assertEquals(ShelfcarrelStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(120f))
        h.dispatch(ShelfcarrelEvent.SetDesk(1200f))
        h.dispatch(ShelfcarrelEvent.Reset)
        assertEquals(ShelfcarrelStage.Empty, h.stage)
        assertFalse(h.state.tooNarrow)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(120f))
        h.dispatch(ShelfcarrelEvent.SetCell(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfcarrelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `high cell and desk saturate usable at one`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(1600f))
        h.dispatch(ShelfcarrelEvent.SetDesk(900f))
        assertEquals(1f, h.state.usable, 1e-4f)
        assertFalse(h.state.tooNarrow)
    }

    // 主路径：格宽等于下限 600dp 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `cell equal lower bound clamps neither`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(600f))
        assertEquals(600f, h.state.spec.cellWidthDp, 1e-4f)
        assertEquals(ShelfcarrelMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：桌深等于上限 900dp 不钳制，不计 clamped。
    @Test
    fun `desk equal upper bound clamps neither`() {
        val h = ShelfcarrelHost()
        h.dispatch(ShelfcarrelEvent.SetCell(900f))
        h.dispatch(ShelfcarrelEvent.SetDesk(900f))
        assertEquals(900f, h.state.spec.deskDepthDp, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
