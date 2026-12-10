package io.legado.app.core.host.pageturneffect

import io.legado.app.core.host.pageturneffect.PageTurnEffectHost
import io.legado.app.core.host.pageturneffect.PageTurnEffectStats
import io.legado.app.core.host.pageturneffect.PageTurnEvent
import io.legado.app.core.host.pageturneffect.TurnKind
import io.legado.app.core.host.pageturneffect.TurnMark
import io.legado.app.core.host.pageturneffect.TurnStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页效果状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PageTurnEffectHostTest {

    private fun host() = PageTurnEffectHost()

    @Test
    fun `fresh host starts in empty stage`() {
        val h = host()
        assertEquals(TurnStage.Empty, h.stage)
        assertFalse(h.state.dragging)
        assertEquals(0f, h.state.dragRatio, 0f)
        assertEquals(0L, h.state.settleMs)
    }

    @Test
    fun `begin drag marks dragging and resets ratio`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(40f))
        assertTrue(h.state.dragging)
        assertEquals(TurnStage.Ready, h.stage)
        assertEquals(0f, h.state.dragRatio, 0f)
    }

    @Test
    fun `drag moves ratio up monotonically within bounds`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(100f))
        val first = h.state.dragRatio
        h.dispatch(PageTurnEvent.Drag(200f))
        val second = h.state.dragRatio
        assertTrue(first in 0f..1f)
        assertTrue(second in 0f..1f)
        assertTrue(second >= first)
    }

    @Test
    fun `drag beyond right edge clamps to one and counts clamped`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(900f))
        assertEquals(1f, h.state.dragRatio, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TurnMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `drag beyond left edge clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(200f))
        h.dispatch(PageTurnEvent.Drag(-900f))
        assertEquals(0f, h.state.dragRatio, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `fast flick past half completes page turn`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(300f))
        h.dispatch(PageTurnEvent.EndDrag(1500f))
        assertFalse(h.state.dragging)
        assertEquals("COMPLETED", h.lastHint)
        assertEquals(PageTurnEffectHost.MIN_SETTLE_MS, h.state.settleMs)
    }

    @Test
    fun `fast flick below half ratio rebounds`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(100f))
        h.dispatch(PageTurnEvent.EndDrag(1500f))
        assertEquals("REBOUND", h.lastHint)
        assertFalse(h.state.dragging)
    }

    @Test
    fun `slow velocity rebounds even at full ratio`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(300f))
        h.dispatch(PageTurnEvent.EndDrag(100f))
        assertEquals("REBOUND", h.lastHint)
    }

    @Test
    fun `settle duration always clamps into range`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(150f))
        h.dispatch(PageTurnEvent.EndDrag(0f))
        assertTrue(h.state.settleMs in PageTurnEffectHost.MIN_SETTLE_MS..PageTurnEffectHost.MAX_SETTLE_MS)
    }

    @Test
    fun `rebound settle scales with remaining distance`() {
        val nearFull = host()
        nearFull.dispatch(PageTurnEvent.BeginDrag(0f))
        nearFull.dispatch(PageTurnEvent.Drag(300f))
        nearFull.dispatch(PageTurnEvent.EndDrag(0f))
        assertEquals(PageTurnEffectHost.MAX_SETTLE_MS, nearFull.state.settleMs)

        val nearEmpty = host()
        nearEmpty.dispatch(PageTurnEvent.BeginDrag(0f))
        nearEmpty.dispatch(PageTurnEvent.Drag(1f))
        nearEmpty.dispatch(PageTurnEvent.EndDrag(0f))
        assertEquals(PageTurnEffectHost.MIN_SETTLE_MS, nearEmpty.state.settleMs)
    }

    @Test
    fun `curl on portrait falls back to slide and degrades`() {
        val h = host()
        h.viewAspectRatio = 1.0f
        h.dispatch(PageTurnEvent.SetKind(TurnKind.CURL))
        assertEquals(TurnKind.SLIDE, h.state.kind)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(TurnMark.DEGRADED, h.lastMark)
        assertEquals(TurnStage.Degraded, h.stage)
        assertEquals("CURL_DEGRADED", h.lastHint)
    }

    @Test
    fun `curl allowed on landscape`() {
        val h = host()
        h.viewAspectRatio = 1.5f
        h.dispatch(PageTurnEvent.SetKind(TurnKind.CURL))
        assertEquals(TurnKind.CURL, h.state.kind)
        assertEquals(0, h.stats.degradedCount)
    }

    @Test
    fun `drag before begin is rejected without throwing`() {
        val h = host()
        h.dispatch(PageTurnEvent.Drag(10f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TurnMark.REJECTED, h.lastMark)
        assertEquals("NO_DRAG", h.lastHint)
    }

    @Test
    fun `end drag before begin is rejected`() {
        val h = host()
        h.dispatch(PageTurnEvent.EndDrag(500f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("NO_DRAG", h.lastHint)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(120f))
        h.dispatch(PageTurnEvent.Reset)
        assertEquals(TurnStage.Empty, h.stage)
        assertFalse(h.state.dragging)
        assertEquals(0f, h.state.dragRatio, 0f)
        assertEquals(0L, h.state.settleMs)
    }

    @Test
    fun `tick carries external clock value`() {
        val h = host()
        h.dispatch(PageTurnEvent.Tick(1736080000123L))
        assertEquals(1736080000123L, h.lastTickMs)
    }

    @Test
    fun `nan velocity lands failed and counts invalid`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.EndDrag(Float.NaN))
        assertEquals(TurnStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TurnMark.INVALID, h.lastMark)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(0f))
        h.dispatch(PageTurnEvent.Drag(100f))
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(PageTurnEffectStats.Empty.eventTotal, 0)
        assertNull(h.reason)
    }

    @Test
    fun `nan anchor lands failed and counts invalid`() {
        val h = host()
        h.dispatch(PageTurnEvent.BeginDrag(Float.NaN))
        assertEquals(TurnStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TurnMark.INVALID, h.lastMark)
        assertEquals("BAD_ANCHOR", h.lastHint)
    }

    @Test
    fun `set kind fade stays plain and reject keeps reason`() {
        val h = host()
        h.dispatch(PageTurnEvent.SetKind(TurnKind.FADE))
        assertEquals(TurnKind.FADE, h.state.kind)
        assertEquals(TurnMark.PLAIN, h.lastMark)

        val rejected = host()
        rejected.dispatch(PageTurnEvent.Drag(10f))
        assertEquals("NO_DRAG", rejected.lastHint)
        assertTrue(rejected.reason != null && rejected.reason!!.isNotBlank())
    }
}
