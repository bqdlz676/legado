package io.legado.app.core.host.shelfabacus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架柱顶板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfabacusHostTest {

    @Test
    fun `fresh host starts empty with zero bearing and no warp`() {
        val h = ShelfabacusHost()
        assertEquals(ShelfabacusStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertFalse(h.state.warped)
    }

    @Test
    fun `set span seeds condition and lands ready`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        assertEquals(ShelfabacusStage.Ready, h.stage)
        assertEquals(200f, h.state.spec.plateSpanMm, 1e-4f)
    }

    @Test
    fun `standard span and eave compute half bearing without warp`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(60f))
        // 200/400×0.6 + 60/120×0.4 = 0.3 + 0.2 = 0.5，不判翘曲。
        assertEquals(0.5f, h.state.bearing, 1e-4f)
        assertFalse(h.state.warped)
        assertEquals(ShelfabacusStage.Ready, h.stage)
    }

    @Test
    fun `span below eighty clamps to eighty and counts clamped`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(120f))
        assertEquals(80f, h.state.spec.plateSpanMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfabacusMark.CLAMPED, h.lastMark)
        assertEquals(ShelfabacusStage.Degraded, h.stage)
    }

    @Test
    fun `span above four hundred clamps to four hundred`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(500f))
        assertEquals(400f, h.state.spec.plateSpanMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative eave clamps to zero and high eave clamps to one twenty`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(-10f))
        assertEquals(0f, h.state.spec.eaveMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfabacusEvent.SetEave(200f))
        assertEquals(120f, h.state.spec.eaveMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `eave above ninety marks warped and degrades`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(100f))
        assertTrue(h.state.warped)
        assertEquals(1, h.stats.warpedCount)
        assertEquals(ShelfabacusMark.WARPED, h.lastMark)
        assertEquals(ShelfabacusStage.Degraded, h.stage)
    }

    @Test
    fun `eave exactly ninety does not warp`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(90f))
        assertFalse(h.state.warped)
        assertEquals(ShelfabacusMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max span and eave yield full bearing`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(400f))
        h.dispatch(ShelfabacusEvent.SetEave(120f))
        assertEquals(1f, h.state.bearing, 1e-4f)
        // 出檐 120>90 翘曲闸（主件 ShelfabacusHost.kt:48、170），warped=true。
        assertTrue(h.state.warped)
    }

    @Test
    fun `repeating same span and eave is idempotent`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(60f))
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(60f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfabacusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.bearing, 1e-4f)
    }

    @Test
    fun `set eave before span is rejected and stays empty`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetEave(60f))
        assertEquals(ShelfabacusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfabacusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite span enters failed and later events are rejected`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(Float.POSITIVE_INFINITY))
        assertEquals(ShelfabacusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfabacusEvent.SetEave(60f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfabacusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(60f))
        h.dispatch(ShelfabacusEvent.Reset)
        assertEquals(ShelfabacusStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(120f))
        h.dispatch(ShelfabacusEvent.SetSpan(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 120∈[80,400] 合规不钳制（主件 ShelfabacusHost.kt:127）；出檐未设不命中幂等（idempotent 需 rawEave!=null），clampedCount=0、idempotentCount=0。
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = ShelfabacusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：板宽等于下限 80 不钳制，承托余量按 80/400×0.6 折算。
    @Test
    fun `span equal lower bound clamps neither`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(80f))
        assertEquals(80f, h.state.spec.plateSpanMm, 1e-4f)
        assertEquals(ShelfabacusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0.12f, h.state.bearing, 1e-4f)
    }

    // 边界：板宽等于上限 400 不钳制，出檐为零时承托余量为 0.6。
    @Test
    fun `span equal upper bound clamps neither`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(400f))
        assertEquals(400f, h.state.spec.plateSpanMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0.6f, h.state.bearing, 1e-4f)
    }

    @Test
    fun `repeated span event does not re-count warped`() {
        val h = ShelfabacusHost()
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        h.dispatch(ShelfabacusEvent.SetEave(100f))
        assertTrue(h.state.warped)
        assertEquals(1, h.stats.warpedCount)
        h.dispatch(ShelfabacusEvent.SetSpan(200f))
        assertTrue(h.state.warped)
        assertEquals(1, h.stats.warpedCount)
    }
}
