package io.legado.app.core.host.ribbonplace

import io.legado.app.core.host.ribbonplace.RibbonplaceEvent
import io.legado.app.core.host.ribbonplace.RibbonplaceHost
import io.legado.app.core.host.ribbonplace.RibbonplaceMark
import io.legado.app.core.host.ribbonplace.RibbonplaceStage
import io.legado.app.core.host.ribbonplace.RibbonplaceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖放落点状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonplaceHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = RibbonplaceHost()
        assertEquals(RibbonplaceStage.Empty, h.stage)
        assertFalse(h.state.hasResult)
    }

    @Test
    fun `drop middle of page yields five hundred permille without snap`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 400, nowMs = 1001L))
        assertEquals(RibbonplaceStage.Ready, h.stage)
        assertEquals(500, h.state.result.permille)
        assertEquals(-1, h.state.result.anchorIndex)
        assertFalse(h.state.result.snapped)
        assertEquals(400, h.state.result.rawY)
        assertEquals(400, h.state.result.snappedY)
    }

    @Test
    fun `drag below zero clamps to top and counts clamped`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = -20, nowMs = 1001L))
        assertEquals(0, h.state.result.rawY)
        assertEquals(0, h.state.result.permille)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RibbonplaceMark.CLAMPED, h.lastMark)
        assertEquals(RibbonplaceStage.Degraded, h.stage)
    }

    @Test
    fun `drag above page height clamps to bottom and yields full permille`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 860, nowMs = 1001L))
        assertEquals(800, h.state.result.rawY)
        assertEquals(1000, h.state.result.permille)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `drop near anchor snaps within radius`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.SetAnchors(listOf(100, 300, 600), nowMs = 1001L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 110, nowMs = 1002L))
        assertTrue(h.state.result.snapped)
        assertEquals(0, h.state.result.anchorIndex)
        assertEquals(100, h.state.result.snappedY)
        assertEquals(137, h.state.result.permille)
    }

    @Test
    fun `drop far from anchors does not snap`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.SetAnchors(listOf(100, 600), nowMs = 1001L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 300, nowMs = 1002L))
        assertFalse(h.state.result.snapped)
        assertEquals(-1, h.state.result.anchorIndex)
        assertEquals(300, h.state.result.snappedY)
    }

    @Test
    fun `nearest anchor tie resolves to first candidate`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        // 两侧等距 20px，落在 24px 吸附半径内；并列时保留首候选。
        h.dispatch(RibbonplaceEvent.SetAnchors(listOf(100, 140), nowMs = 1001L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 120, nowMs = 1002L))
        assertEquals(0, h.state.result.anchorIndex)
        assertEquals(100, h.state.result.snappedY)
    }

    @Test
    fun `anchors outside page range are filtered and count invalid`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.SetAnchors(listOf(-5, 900, 300), nowMs = 1001L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RibbonplaceMark.INVALID, h.lastMark)
        assertEquals(RibbonplaceStage.Degraded, h.stage)
        h.dispatch(RibbonplaceEvent.Drop(dragY = 300, nowMs = 1002L))
        assertTrue(h.state.result.snapped)
        assertEquals(0, h.state.result.anchorIndex)
    }

    @Test
    fun `repeated identical drop is idempotent`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 400, nowMs = 1001L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 400, nowMs = 1002L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(RibbonplaceMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.droppedCount)
    }

    @Test
    fun `drop before bind is rejected`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Drop(dragY = 400, nowMs = 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonplaceMark.REJECTED, h.lastMark)
        assertEquals(RibbonplaceStage.Empty, h.stage)
    }

    @Test
    fun `non positive page height enters failed and later events are rejected`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 0, nowMs = 1000L))
        assertEquals(RibbonplaceStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbonplaceEvent.Drop(dragY = 400, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 400, nowMs = 1001L))
        h.dispatch(RibbonplaceEvent.Reset)
        assertEquals(RibbonplaceStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertFalse(h.state.hasResult)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = -10, nowMs = 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2L, snap["eventTotal"])
        assertEquals(1L, snap["droppedCount"])
        assertEquals(1L, snap["clampedCount"])
        assertEquals(1001L, snap["lastStamp"])
        val emptySnap = RibbonplaceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }

    @Test
    fun `drag zero sits on lower bound without clamp`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 0, nowMs = 1001L))
        assertEquals(0, h.state.result.rawY)
        assertEquals(0, h.state.result.permille)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(RibbonplaceMark.PLAIN, h.lastMark)
        assertEquals(RibbonplaceStage.Ready, h.stage)
    }

    @Test
    fun `drag page height sits on upper bound without clamp`() {
        val h = RibbonplaceHost()
        h.dispatch(RibbonplaceEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonplaceEvent.Drop(dragY = 800, nowMs = 1001L))
        assertEquals(800, h.state.result.rawY)
        assertEquals(1000, h.state.result.permille)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(RibbonplaceMark.PLAIN, h.lastMark)
    }
}
