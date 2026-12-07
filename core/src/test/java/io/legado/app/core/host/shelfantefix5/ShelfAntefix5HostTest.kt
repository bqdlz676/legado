package io.legado.app.core.host.shelfantefix5

import io.legado.app.core.host.shelfantefix5.Shelfantefix5Event
import io.legado.app.core.host.shelfantefix5.ShelfAntefix5Host
import io.legado.app.core.host.shelfantefix5.Shelfantefix5Mark
import io.legado.app.core.host.shelfantefix5.Shelfantefix5Stage
import io.legado.app.core.host.shelfantefix5.ShelfAntefix5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓦檐饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfAntefix5HostTest {

    @Test
    fun `fresh host starts empty with zero ornament and not brittle`() {
        val h = ShelfAntefix5Host()
        assertEquals(Shelfantefix5Stage.Empty, h.stage)
        assertEquals(0f, h.state.ornament, 1e-6f)
        assertFalse(h.state.brittle)
    }

    @Test
    fun `set leaves lands ready with configured leaves`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        assertEquals(Shelfantefix5Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.leaves)
    }

    @Test
    fun `full leaves and full palmette computes full ornament`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(14))
        h.dispatch(Shelfantefix5Event.SetPalmette(220))
        assertEquals(1f, h.state.ornament, 1e-6f)
        assertEquals(Shelfantefix5Stage.Ready, h.stage)
    }

    @Test
    fun `minimum leaves and minimum palmette compute low ornament`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(3))
        h.dispatch(Shelfantefix5Event.SetPalmette(40))
        assertEquals(0.1981f, h.state.ornament, 1e-3f)
    }

    @Test
    fun `mid values compute mid ornament`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        h.dispatch(Shelfantefix5Event.SetPalmette(130))
        assertEquals(0.5812f, h.state.ornament, 1e-3f)
    }

    @Test
    fun `leaves below three and above fourteen both clamp`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(1))
        assertEquals(3, h.state.spec.leaves)
        h.dispatch(Shelfantefix5Event.SetLeaves(20))
        assertEquals(14, h.state.spec.leaves)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfantefix5Stage.Degraded, h.stage)
    }

    @Test
    fun `palmette below forty and above two twenty both clamp`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        h.dispatch(Shelfantefix5Event.SetPalmette(20))
        assertEquals(40, h.state.spec.palmetteMm)
        h.dispatch(Shelfantefix5Event.SetPalmette(300))
        assertEquals(220, h.state.spec.palmetteMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow palmette marks brittle and counts`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        h.dispatch(Shelfantefix5Event.SetPalmette(60))
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
        assertEquals(Shelfantefix5Stage.Degraded, h.stage)
        assertEquals(Shelfantefix5Mark.BRITTLE, h.lastMark)
    }

    @Test
    fun `palmette at seventy stays not brittle`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        h.dispatch(Shelfantefix5Event.SetPalmette(70))
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
    }

    @Test
    fun `repeated same leaves is idempotent and state unchanged`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        val before = h.state.ornament
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfantefix5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.ornament, 1e-6f)
        assertEquals(8, h.state.spec.leaves)
    }

    @Test
    fun `repeated same palmette is idempotent`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        h.dispatch(Shelfantefix5Event.SetPalmette(130))
        h.dispatch(Shelfantefix5Event.SetPalmette(130))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(130, h.state.spec.palmetteMm)
    }

    @Test
    fun `palmette before leaves is rejected and stays empty`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetPalmette(130))
        assertEquals(Shelfantefix5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfantefix5Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.palmetteMm)
    }

    @Test
    fun `brittle is not judged before palmette setter succeeds`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        val successBefore = h.stats.successCount
        h.dispatch(Shelfantefix5Event.SetLeaves(8))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetPalmette(130))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(1))
        h.dispatch(Shelfantefix5Event.SetPalmette(20))
        h.dispatch(Shelfantefix5Event.Reset)
        assertEquals(Shelfantefix5Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.leaves)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfAntefix5Host()
        h.dispatch(Shelfantefix5Event.SetLeaves(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfAntefix5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
