package io.legado.app.core.host.shelfmetope

import io.legado.app.core.host.shelfmetope.ShelfmetopeEvent
import io.legado.app.core.host.shelfmetope.ShelfmetopeHost
import io.legado.app.core.host.shelfmetope.ShelfmetopeMark
import io.legado.app.core.host.shelfmetope.ShelfmetopeStage
import io.legado.app.core.host.shelfmetope.ShelfmetopeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 间板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmetopeHostTest {

    @Test
    fun `fresh host is empty with zero rhythm`() {
        val h = ShelfmetopeHost()
        assertEquals(ShelfmetopeStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-6f)
        assertEquals(false, h.state.hollow)
    }

    @Test
    fun `set normal width lands ready`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        assertEquals(ShelfmetopeStage.Ready, h.stage)
        assertEquals(200f, h.state.spec.panelWidthMm, 1e-6f)
    }

    @Test
    fun `width below lower bound clamps to forty`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(10f))
        assertEquals(40f, h.state.spec.panelWidthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmetopeMark.CLAMPED, h.lastMark)
        assertEquals(ShelfmetopeStage.Degraded, h.stage)
    }

    @Test
    fun `width above upper bound clamps to nine hundred`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(1200f))
        assertEquals(900f, h.state.spec.panelWidthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below lower bound clamps to zero`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(-4f))
        assertEquals(0f, h.state.spec.reliefDepthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above upper bound clamps to sixty`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(90f))
        assertEquals(60f, h.state.spec.reliefDepthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below five marks hollow`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(2f))
        assertEquals(true, h.state.hollow)
        assertEquals(1, h.stats.hollowCount)
        assertEquals(ShelfmetopeMark.HOLLOW, h.lastMark)
        assertEquals(ShelfmetopeStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing width after hollow does not double count`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(2f))
        assertEquals(1, h.stats.hollowCount)
        // 同态再发板宽：空洞仍成立，板宽事件只回读，计数不再增加。
        h.dispatch(ShelfmetopeEvent.SetWidth(180f))
        assertTrue(h.state.hollow)
        assertEquals(1, h.stats.hollowCount)
    }

    @Test
    fun `depth equal five does not mark hollow`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(5f))
        assertEquals(false, h.state.hollow)
        assertEquals(0, h.stats.hollowCount)
    }

    @Test
    fun `depth above five does not mark hollow`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(12f))
        assertEquals(false, h.state.hollow)
        assertEquals(ShelfmetopeStage.Ready, h.stage)
    }

    @Test
    fun `full extent yields rhythm one`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(900f))
        h.dispatch(ShelfmetopeEvent.SetDepth(60f))
        assertEquals(1f, h.state.rhythm, 1e-6f)
    }

    @Test
    fun `min width and zero depth yields low rhythm`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(40f))
        h.dispatch(ShelfmetopeEvent.SetDepth(0f))
        val expected = 40f / 900f * 0.55f
        assertEquals(expected, h.state.rhythm, 1e-6f)
        assertTrue(h.state.rhythm < 0.1f)
    }

    @Test
    fun `half extent yields rhythm half`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(450f))
        h.dispatch(ShelfmetopeEvent.SetDepth(30f))
        assertEquals(0.5f, h.state.rhythm, 1e-6f)
    }

    @Test
    fun `repeated same width and depth counts idempotent`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(10f))
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ShelfmetopeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated same depth counts idempotent`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(10f))
        h.dispatch(ShelfmetopeEvent.SetDepth(10f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `set depth before width is rejected`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetDepth(8f))
        assertEquals(ShelfmetopeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmetopeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan width drives host to failed`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(Float.NaN))
        assertEquals(ShelfmetopeStage.Failed, h.stage)
        assertEquals(ShelfmetopeMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failed is rejected`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(Float.NaN))
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmetopeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears spec but keeps accumulated stats`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.Reset)
        assertEquals(ShelfmetopeStage.Empty, h.stage)
        assertEquals(40f, h.state.spec.panelWidthMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ShelfmetopeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `hollow state survives later width event readback`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(3f))
        h.dispatch(ShelfmetopeEvent.SetWidth(260f))
        assertEquals(true, h.state.hollow)
    }

    // 主路径：板宽等于下限 40mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(40f))
        assertEquals(40f, h.state.spec.panelWidthMm, 1e-6f)
        assertEquals(ShelfmetopeMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：浮雕深度等于上限 60mm 不钳制，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelfmetopeHost()
        h.dispatch(ShelfmetopeEvent.SetWidth(200f))
        h.dispatch(ShelfmetopeEvent.SetDepth(60f))
        assertEquals(60f, h.state.spec.reliefDepthMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
