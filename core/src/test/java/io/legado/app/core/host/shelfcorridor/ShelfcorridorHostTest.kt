package io.legado.app.core.host.shelfcorridor

import io.legado.app.core.host.shelfcorridor.CorridorMark
import io.legado.app.core.host.shelfcorridor.CorridorStage
import io.legado.app.core.host.shelfcorridor.ShelfcorridorEvent
import io.legado.app.core.host.shelfcorridor.ShelfcorridorHost
import io.legado.app.core.host.shelfcorridor.ShelfcorridorStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架过道状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcorridorHostTest {

    @Test
    fun `fresh host starts empty with zero comfort and no cramped`() {
        val h = ShelfcorridorHost()
        assertEquals(CorridorStage.Empty, h.stage)
        assertEquals(0f, h.state.reachComfort, 1e-4f)
        assertFalse(h.state.cramped)
        assertEquals(500f, h.state.spec.aisleWidthMm, 1e-4f)
        assertEquals(900f, h.state.spec.shelfHeightMm, 1e-4f)
    }

    @Test
    fun `set aisle seeds condition and lands ready`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(1250f))
        assertEquals(CorridorStage.Ready, h.stage)
        assertEquals(1250f, h.state.spec.aisleWidthMm, 1e-4f)
        assertEquals(0.55f, h.state.reachComfort, 1e-4f)
    }

    @Test
    fun `aisle out of range clamps to bounds`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(100f))
        assertEquals(500f, h.state.spec.aisleWidthMm, 1e-4f)
        h.dispatch(ShelfcorridorEvent.SetAisle(3000f))
        assertEquals(2000f, h.state.spec.aisleWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(CorridorMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height out of range clamps to bounds`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(1250f))
        h.dispatch(ShelfcorridorEvent.SetHeight(500f))
        assertEquals(900f, h.state.spec.shelfHeightMm, 1e-4f)
        h.dispatch(ShelfcorridorEvent.SetHeight(3000f))
        assertEquals(2400f, h.state.spec.shelfHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow aisle with tall shelf flags cramped and counts it`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(500f))
        h.dispatch(ShelfcorridorEvent.SetHeight(2400f))
        assertEquals(0f, h.state.reachComfort, 1e-4f)
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(CorridorMark.CRAMPED, h.lastMark)
        assertEquals(CorridorStage.Degraded, h.stage)
    }

    @Test
    fun `later aisle event keeps cramped without double count`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(500f))
        h.dispatch(ShelfcorridorEvent.SetHeight(2400f))
        assertTrue(h.state.cramped)
        h.dispatch(ShelfcorridorEvent.SetAisle(520f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }

    @Test
    fun `cramped clears then re-enters counts second time`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(500f))
        h.dispatch(ShelfcorridorEvent.SetHeight(2400f))
        assertEquals(1, h.stats.crampedCount)
        h.dispatch(ShelfcorridorEvent.SetAisle(1125f))
        assertFalse(h.state.cramped)
        h.dispatch(ShelfcorridorEvent.SetAisle(500f))
        assertTrue(h.state.cramped)
        assertEquals(2, h.stats.crampedCount)
    }

    @Test
    fun `set height before aisle set is rejected and stays empty`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetHeight(1650f))
        assertEquals(CorridorStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CorridorMark.REJECTED, h.lastMark)
        assertEquals(900f, h.state.spec.shelfHeightMm, 1e-4f)
    }

    @Test
    fun `repeating same aisle and height is idempotent and keeps state`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(1250f))
        h.dispatch(ShelfcorridorEvent.SetHeight(1650f))
        h.dispatch(ShelfcorridorEvent.SetAisle(1250f))
        h.dispatch(ShelfcorridorEvent.SetHeight(1650f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(CorridorMark.IDEMPOTENT, h.lastMark)
        assertEquals(1650f, h.state.spec.shelfHeightMm, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(100f))
        h.dispatch(ShelfcorridorEvent.SetAisle(100f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `comfort at exactly twenty five percent does not cramped`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(1125f))
        h.dispatch(ShelfcorridorEvent.SetHeight(2400f))
        assertEquals(0.25f, h.state.reachComfort, 1e-4f)
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `comfort blends aisle and height terms`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(1250f))
        h.dispatch(ShelfcorridorEvent.SetHeight(1650f))
        assertEquals(0.425f, h.state.reachComfort, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(500f))
        h.dispatch(ShelfcorridorEvent.SetHeight(2400f))
        h.dispatch(ShelfcorridorEvent.Reset)
        assertEquals(CorridorStage.Empty, h.stage)
        assertFalse(h.state.cramped)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(1250f))
        h.dispatch(ShelfcorridorEvent.SetHeight(Float.NaN))
        assertEquals(CorridorStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcorridorEvent.SetAisle(1000f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CorridorMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcorridorHost()
        h.dispatch(ShelfcorridorEvent.SetAisle(100f))
        h.dispatch(ShelfcorridorEvent.SetAisle(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfcorridorStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
