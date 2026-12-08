package io.legado.app.core.host.shelfnebris

import io.legado.app.core.host.shelfnebris.ShelfnebrisEvent
import io.legado.app.core.host.shelfnebris.ShelfnebrisHost
import io.legado.app.core.host.shelfnebris.ShelfnebrisMark
import io.legado.app.core.host.shelfnebris.ShelfnebrisStage
import io.legado.app.core.host.shelfnebris.ShelfnebrisStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鹿皮状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfnebrisHostTest {

    @Test
    fun `fresh host starts empty with zero spec and soft`() {
        val h = ShelfnebrisHost()
        assertEquals(ShelfnebrisStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.hideThicknessMm, 1e-6f)
        assertEquals(0, h.state.spec.tanningRounds)
        assertEquals(0f, h.state.suppleness, 1e-6f)
        assertFalse(h.state.hardened)
    }

    @Test
    fun `set hide lands ready with configured thickness`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        assertEquals(ShelfnebrisStage.Ready, h.stage)
        assertEquals(5f, h.state.spec.hideThicknessMm, 1e-6f)
    }

    @Test
    fun `set hide and tan computes suppleness at midpoint`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(4.25f))
        h.dispatch(ShelfnebrisEvent.SetTan(5))
        assertEquals(0.5f, h.state.suppleness, 1e-6f)
    }

    @Test
    fun `hide below half clamps to half and counts clamped`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(0.1f))
        assertEquals(0.5f, h.state.spec.hideThicknessMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfnebrisStage.Degraded, h.stage)
        assertEquals(ShelfnebrisMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `hide above eight clamps to eight`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(12f))
        assertEquals(8f, h.state.spec.hideThicknessMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tan below zero clamps zero and above ten clamps ten`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        h.dispatch(ShelfnebrisEvent.SetTan(-3))
        assertEquals(0, h.state.spec.tanningRounds)
        h.dispatch(ShelfnebrisEvent.SetTan(20))
        assertEquals(10, h.state.spec.tanningRounds)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `one tan round hardens hide and counts hardened`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        h.dispatch(ShelfnebrisEvent.SetTan(1))
        assertTrue(h.state.hardened)
        assertEquals(1, h.stats.hardenedCount)
        assertEquals(ShelfnebrisStage.Degraded, h.stage)
        assertEquals(ShelfnebrisMark.HARDENED, h.lastMark)
    }

    @Test
    fun `two tan rounds stay soft`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        h.dispatch(ShelfnebrisEvent.SetTan(2))
        assertFalse(h.state.hardened)
        assertEquals(0, h.stats.hardenedCount)
    }

    @Test
    fun `suppleness spans zero to full across range`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(8f))
        h.dispatch(ShelfnebrisEvent.SetTan(0))
        assertEquals(0f, h.state.suppleness, 1e-6f)
        h.dispatch(ShelfnebrisEvent.SetHide(0.5f))
        h.dispatch(ShelfnebrisEvent.SetTan(10))
        assertEquals(1f, h.state.suppleness, 1e-6f)
    }

    @Test
    fun `tan buffered before hide still reports empty`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetTan(5))
        assertEquals(ShelfnebrisStage.Empty, h.stage)
        assertEquals(5, h.state.spec.tanningRounds)
    }

    @Test
    fun `non finite hide fails the host`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(Float.NaN))
        assertEquals(ShelfnebrisStage.Failed, h.stage)
        assertEquals(ShelfnebrisMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `repeating same hide and tan counts idempotent`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(0.1f))
        h.dispatch(ShelfnebrisEvent.SetTan(1))
        h.dispatch(ShelfnebrisEvent.Reset)
        assertEquals(ShelfnebrisStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.hideThicknessMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(0.1f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfnebrisStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `boundary thickness and tan are not clamped`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(0.5f))
        h.dispatch(ShelfnebrisEvent.SetHide(8f))
        h.dispatch(ShelfnebrisEvent.SetTan(0))
        h.dispatch(ShelfnebrisEvent.SetTan(10))
        assertEquals(0, h.stats.clampedCount)
    }

    // 主路径：皮张厚度等于下限 0.5mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `hide equal lower bound clamps neither`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(0.5f))
        assertEquals(0.5f, h.state.spec.hideThicknessMm, 1e-6f)
        assertEquals(ShelfnebrisMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：鞣制轮次等于上限 10 不钳制，回读轮次，不计 clamped。
    @Test
    fun `tan equal upper bound clamps neither`() {
        val h = ShelfnebrisHost()
        h.dispatch(ShelfnebrisEvent.SetHide(5f))
        h.dispatch(ShelfnebrisEvent.SetTan(10))
        assertEquals(10, h.state.spec.tanningRounds)
        assertEquals(0, h.stats.clampedCount)
    }
}
