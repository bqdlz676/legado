package io.legado.app.core.host.shelfpolyspaston

import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonEvent
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonHost
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonMark
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStage
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑轮组状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpolyspastonHostTest {

    private fun host() = ShelfpolyspastonHost()

    private fun ropes(h: ShelfpolyspastonHost, n: Int) {
        h.dispatch(ShelfpolyspastonEvent.SetRopes(n))
    }

    private fun sheave(h: ShelfpolyspastonHost, mm: Int) {
        h.dispatch(ShelfpolyspastonEvent.SetSheave(mm))
    }

    @Test
    fun `initial host empty with zero lift and not jammed`() {
        val h = host()
        assertEquals(ShelfpolyspastonStage.Empty, h.stage)
        assertEquals(0f, h.state.lift, 1e-6f)
        assertFalse(h.state.jammed)
        assertEquals(0, h.state.spec.ropes)
        assertEquals(0, h.state.spec.sheaveMm)
    }

    @Test
    fun `set ropes lands ready with plain mark`() {
        val h = host()
        ropes(h, 3)
        assertEquals(ShelfpolyspastonStage.Ready, h.stage)
        assertEquals(ShelfpolyspastonMark.PLAIN, h.lastMark)
        assertEquals(3, h.state.spec.ropes)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `six ropes three hundred sheave reaches full lift`() {
        val h = host()
        ropes(h, 6)
        sheave(h, 300)
        assertEquals(1f, h.state.lift, 1e-6f)
        assertEquals(ShelfpolyspastonStage.Ready, h.stage)
    }

    @Test
    fun `one rope forty sheave computes low lift`() {
        val h = host()
        ropes(h, 1)
        sheave(h, 40)
        assertEquals(0.1567f, h.state.lift, 1e-3f)
    }

    @Test
    fun `three ropes one seventy sheave computes half lift`() {
        val h = host()
        ropes(h, 3)
        sheave(h, 170)
        assertEquals(0.52f, h.state.lift, 1e-6f)
    }

    @Test
    fun `ropes below one and above six both clamp`() {
        val h = host()
        ropes(h, 0)
        assertEquals(1, h.state.spec.ropes)
        ropes(h, 9)
        assertEquals(6, h.state.spec.ropes)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfpolyspastonMark.CLAMPED, h.lastMark)
        assertEquals(ShelfpolyspastonStage.Degraded, h.stage)
    }

    @Test
    fun `sheave below forty and above three hundred both clamp`() {
        val h = host()
        ropes(h, 3)
        sheave(h, 20)
        assertEquals(40, h.state.spec.sheaveMm)
        sheave(h, 400)
        assertEquals(300, h.state.spec.sheaveMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `single rope jams and counts`() {
        val h = host()
        ropes(h, 1)
        assertTrue(h.state.jammed)
        assertEquals(1, h.stats.jammedCount)
        assertEquals(ShelfpolyspastonMark.JAMMED, h.lastMark)
        assertEquals(ShelfpolyspastonStage.Degraded, h.stage)
    }

    @Test
    fun `two ropes stay unjammed`() {
        val h = host()
        ropes(h, 2)
        assertFalse(h.state.jammed)
        assertEquals(0, h.stats.jammedCount)
        assertEquals(ShelfpolyspastonStage.Ready, h.stage)
    }

    @Test
    fun `sheave before ropes rejected stays empty`() {
        val h = host()
        sheave(h, 170)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpolyspastonMark.REJECTED, h.lastMark)
        assertEquals(ShelfpolyspastonStage.Empty, h.stage)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat same ropes is idempotent`() {
        val h = host()
        ropes(h, 3)
        val before = h.state.lift
        ropes(h, 3)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfpolyspastonMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.lift, 1e-6f)
        assertEquals(3, h.state.spec.ropes)
    }

    @Test
    fun `repeat same sheave is idempotent`() {
        val h = host()
        ropes(h, 3)
        sheave(h, 170)
        sheave(h, 170)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(170, h.state.spec.sheaveMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        ropes(h, 0)
        sheave(h, 400)
        h.dispatch(ShelfpolyspastonEvent.Reset)
        assertEquals(ShelfpolyspastonStage.Empty, h.stage)
        assertFalse(h.state.jammed)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        ropes(h, 0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfpolyspastonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `ropes at lower bound accepted plain`() {
        val h = host()
        ropes(h, 1)
        assertEquals(1, h.state.spec.ropes)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(ShelfpolyspastonMark.JAMMED, h.lastMark)
    }
}
