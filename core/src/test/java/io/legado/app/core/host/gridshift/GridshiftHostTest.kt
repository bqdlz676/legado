package io.legado.app.core.host.gridshift

import io.legado.app.core.host.gridshift.GridshiftEvent
import io.legado.app.core.host.gridshift.GridshiftHost
import io.legado.app.core.host.gridshift.GridshiftMark
import io.legado.app.core.host.gridshift.GridshiftStage
import io.legado.app.core.host.gridshift.GridshiftStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 格线粗细状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GridshiftHostTest {

    @Test
    fun `fresh host is empty with zero snapshot`() {
        val h = GridshiftHost()
        assertEquals(GridshiftStage.Empty, h.stage)
        assertEquals(0, h.state.inner)
        assertFalse(h.state.smudged)
        assertFalse(h.state.overlap)
    }

    @Test
    fun `thin line inside quarter is ready with exact inner`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(GridshiftStage.Ready, h.stage)
        assertEquals(3, h.state.quarter)
        assertEquals(8, h.state.inner)
        assertFalse(h.state.smudged)
        assertEquals(3, h.state.suggestedThickness)
    }

    @Test
    fun `thickness equal quarter stays clean boundary`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(3))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(GridshiftStage.Ready, h.stage)
        assertFalse(h.state.smudged)
    }

    @Test
    fun `thickness above quarter smudges and degrades`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(4))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(GridshiftStage.Degraded, h.stage)
        assertTrue(h.state.smudged)
        assertEquals(4, h.state.inner)
        assertEquals(GridshiftMark.SMUDGED, h.lastMark)
    }

    @Test
    fun `inner subtracts two line widths`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(10))
        assertEquals(6, h.state.inner)
    }

    @Test
    fun `suggested thickness floors to quarter`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(1))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(3, h.state.suggestedThickness)
    }

    @Test
    fun `inner eaten to zero enters failed`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(6))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(GridshiftStage.Failed, h.stage)
        assertTrue(h.state.overlap)
        assertEquals(GridshiftHost.REASON_OVERLAP, h.reason)
    }

    @Test
    fun `side zero hits divide guard and fails`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(0))
        assertEquals(GridshiftStage.Failed, h.stage)
        assertEquals(GridshiftHost.REASON_SIDE_ILLEGAL, h.reason)
    }

    @Test
    fun `negative side enters failed`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetSide(-3))
        assertEquals(GridshiftStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative thickness enters failed`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(-1))
        assertEquals(GridshiftStage.Failed, h.stage)
        assertEquals(GridshiftHost.REASON_THICKNESS_NEGATIVE, h.reason)
    }

    @Test
    fun `tiny side floors suggested thickness to one`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(1))
        h.dispatch(GridshiftEvent.SetSide(3))
        assertEquals(0, h.state.quarter)
        assertEquals(1, h.state.suggestedThickness)
        assertTrue(h.state.smudged)
    }

    @Test
    fun `thickness before side stays empty`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        assertEquals(GridshiftStage.Empty, h.stage)
        assertEquals(0, h.state.inner)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(12))
        h.dispatch(GridshiftEvent.Reset)
        assertEquals(GridshiftStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        // SetThickness、SetSide 各计一次 successCount（Host.kt:95、:110）→ 2
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `events after failed are rejected and counted`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetSide(0))
        h.dispatch(GridshiftEvent.SetThickness(2))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GridshiftMark.REJECTED, h.lastMark)
    }

    @Test
    fun `clean ready increments clean counter`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(1, h.stats.cleanCount)
        assertEquals(0, h.stats.smudgedCount)
    }

    @Test
    fun `smudge event increments smudged counter`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(5))
        h.dispatch(GridshiftEvent.SetSide(12))
        assertEquals(1, h.stats.smudgedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(12))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["cleanCount"])
        val emptySnap = GridshiftStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `spec view echoes current inputs`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(3))
        h.dispatch(GridshiftEvent.SetSide(15))
        val spec = h.spec()
        assertEquals(3, spec.thickness)
        assertEquals(15, spec.side)
    }

    // 边界 · 内径恰为一不被格线相吞。
    @Test
    fun `inner exactly one not overlap`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(5))
        assertEquals(1, h.state.inner)
        assertFalse(h.state.overlap)
    }

    @Test
    fun `清爽糊格相吞分项计数回查`() {
        val h = GridshiftHost()
        h.dispatch(GridshiftEvent.SetThickness(2))
        h.dispatch(GridshiftEvent.SetSide(12))
        h.dispatch(GridshiftEvent.SetThickness(5))
        h.dispatch(GridshiftEvent.SetSide(12))
        h.dispatch(GridshiftEvent.SetSide(0))
        assertEquals(1, h.stats.cleanCount)
        // thickness=5 两次 recompute（SetThickness 5 / SetSide 12）均 > quarter=3，各 +1（Host.kt:145）→ 2
        assertEquals(2, h.stats.smudgedCount)
        assertEquals(1, h.stats.failedCount)
    }
}
