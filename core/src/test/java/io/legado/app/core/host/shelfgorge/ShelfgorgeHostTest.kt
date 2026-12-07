package io.legado.app.core.host.shelfgorge

import io.legado.app.core.host.shelfgorge.GorgeEvent
import io.legado.app.core.host.shelfgorge.ShelfgorgeHost
import io.legado.app.core.host.shelfgorge.ShelfgorgeMark
import io.legado.app.core.host.shelfgorge.ShelfgorgeStage
import io.legado.app.core.host.shelfgorge.ShelfgorgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 槽口状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfgorgeHostTest {

    @Test
    fun `fresh host starts empty with zero holding and not pinching`() {
        val h = ShelfgorgeHost()
        assertEquals(ShelfgorgeStage.Empty, h.stage)
        assertEquals(0f, h.state.holding, 1e-6f)
        assertFalse(h.state.pinching)
    }

    @Test
    fun `set width lands ready with configured width`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(40))
        assertEquals(ShelfgorgeStage.Ready, h.stage)
        assertEquals(40, h.state.spec.slotWidthMm)
    }

    @Test
    fun `width forty depth twenty holds seven tenths`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(40))
        h.dispatch(GorgeEvent.SetDepth(20))
        assertEquals(0.7f, h.state.holding, 1e-6f)
        assertEquals(ShelfgorgeStage.Ready, h.stage)
    }

    @Test
    fun `width eighty depth sixty clamps holding to full one`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(80))
        h.dispatch(GorgeEvent.SetDepth(60))
        assertEquals(1f, h.state.holding, 1e-6f)
    }

    @Test
    fun `width ten depth five marks pinching`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(10))
        h.dispatch(GorgeEvent.SetDepth(5))
        assertTrue(h.state.pinching)
        assertEquals(1, h.stats.pinchedCount)
        assertEquals(ShelfgorgeStage.Degraded, h.stage)
        assertEquals(ShelfgorgeMark.PINCHED, h.lastMark)
    }

    @Test
    fun `width twelve depth three stays not pinching at gate`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(12))
        h.dispatch(GorgeEvent.SetDepth(3))
        assertFalse(h.state.pinching)
        assertEquals(0, h.stats.pinchedCount)
    }

    @Test
    fun `width below six and above eighty both clamp`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(-5))
        assertEquals(6, h.state.spec.slotWidthMm)
        h.dispatch(GorgeEvent.SetWidth(99))
        assertEquals(80, h.state.spec.slotWidthMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfgorgeStage.Degraded, h.stage)
    }

    @Test
    fun `depth below three and above sixty both clamp`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(40))
        h.dispatch(GorgeEvent.SetDepth(0))
        assertEquals(3, h.state.spec.slotDepthMm)
        h.dispatch(GorgeEvent.SetDepth(90))
        assertEquals(60, h.state.spec.slotDepthMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth before width is rejected and stays empty`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetDepth(20))
        assertEquals(ShelfgorgeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfgorgeMark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeated same width is idempotent and unchanged`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(40))
        val before = h.state.holding
        h.dispatch(GorgeEvent.SetWidth(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfgorgeMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.holding, 1e-6f)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `repeated same depth is idempotent`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(40))
        h.dispatch(GorgeEvent.SetDepth(20))
        h.dispatch(GorgeEvent.SetDepth(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(20, h.state.spec.slotDepthMm)
    }

    @Test
    fun `pinching flips off when width raised above gate`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(10))
        h.dispatch(GorgeEvent.SetDepth(5))
        assertTrue(h.state.pinching)
        h.dispatch(GorgeEvent.SetWidth(14))
        assertFalse(h.state.pinching)
        assertEquals(1, h.stats.pinchedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(-5))
        h.dispatch(GorgeEvent.SetDepth(90))
        h.dispatch(GorgeEvent.Reset)
        assertEquals(ShelfgorgeStage.Empty, h.stage)
        assertEquals(0, h.state.spec.slotWidthMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfgorgeHost()
        h.dispatch(GorgeEvent.SetWidth(-5))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfgorgeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
