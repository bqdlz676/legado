package io.legado.app.core.host.shelfarmatura2

import io.legado.app.core.host.shelfarmatura2.Shelfarmatura2Event
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Host
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Mark
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Stage
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 托臂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfArmatura2HostTest {

    @Test
    fun `fresh host starts empty with zero brace and not cracked`() {
        val h = ShelfArmatura2Host()
        assertEquals(ShelfArmatura2Stage.Empty, h.stage)
        assertEquals(0f, h.state.brace, 1e-6f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `set corbels lands ready with configured corbels`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        assertEquals(ShelfArmatura2Stage.Ready, h.stage)
        assertEquals(5, h.state.spec.corbels)
    }

    @Test
    fun `ten corbels and full capital computes full brace`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(10))
        h.dispatch(Shelfarmatura2Event.SetCapital(420))
        assertEquals(1f, h.state.brace, 1e-6f)
        assertEquals(ShelfArmatura2Stage.Ready, h.stage)
    }

    @Test
    fun `two corbels and low capital computes baseline brace`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(2))
        h.dispatch(Shelfarmatura2Event.SetCapital(80))
        assertEquals(0.1952f, h.state.brace, 1e-3f)
    }

    @Test
    fun `mid values compute halfway brace`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(250))
        assertEquals(0.5476f, h.state.brace, 1e-3f)
    }

    @Test
    fun `corbels below two and above ten both clamp`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(1))
        assertEquals(2, h.state.spec.corbels)
        h.dispatch(Shelfarmatura2Event.SetCorbels(12))
        assertEquals(10, h.state.spec.corbels)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfArmatura2Stage.Degraded, h.stage)
    }

    @Test
    fun `capital below eighty and above four twenty both clamp`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(40))
        assertEquals(80, h.state.spec.capitalMm)
        h.dispatch(Shelfarmatura2Event.SetCapital(500))
        assertEquals(420, h.state.spec.capitalMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `capital one twenty marks cracked and counts`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(120))
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
        assertEquals(ShelfArmatura2Stage.Degraded, h.stage)
        assertEquals(ShelfArmatura2Mark.CRACKED, h.lastMark)
    }

    @Test
    fun `corbels event keeps cracked mark without double count`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(120))
        assertTrue(h.state.cracked)
        h.dispatch(Shelfarmatura2Event.SetCorbels(7))
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
    }

    @Test
    fun `capital one thirty stays not cracked`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(130))
        assertFalse(h.state.cracked)
        assertEquals(0, h.stats.crackedCount)
    }

    @Test
    fun `repeated same corbels is idempotent and state unchanged`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        val before = h.state.brace
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfArmatura2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.brace, 1e-6f)
        assertEquals(5, h.state.spec.corbels)
    }

    @Test
    fun `repeated same capital is idempotent`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(250))
        h.dispatch(Shelfarmatura2Event.SetCapital(250))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(250, h.state.spec.capitalMm)
    }

    @Test
    fun `capital before corbels is rejected and stays empty`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCapital(250))
        assertEquals(ShelfArmatura2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(ShelfArmatura2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `second rejected event still counts rejection without success`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCapital(120))
        h.dispatch(Shelfarmatura2Event.SetCapital(130))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(0, h.state.spec.capitalMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(1))
        h.dispatch(Shelfarmatura2Event.SetCapital(500))
        h.dispatch(Shelfarmatura2Event.Reset)
        assertEquals(ShelfArmatura2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.corbels)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfArmatura2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `corbels only leaves brace zero and cracked false under guard`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(10))
        assertEquals(ShelfArmatura2Stage.Ready, h.stage)
        assertEquals(0f, h.state.brace, 1e-6f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `capital below lower bound clamps to eighty and still counts cracked`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(10))
        h.dispatch(Shelfarmatura2Event.SetCapital(50))
        assertEquals(80, h.state.spec.capitalMm)
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.crackedCount)
    }

    @Test
    fun `moving capital off threshold clears snapshot flag`() {
        val h = ShelfArmatura2Host()
        h.dispatch(Shelfarmatura2Event.SetCorbels(5))
        h.dispatch(Shelfarmatura2Event.SetCapital(120))
        assertTrue(h.state.cracked)
        h.dispatch(Shelfarmatura2Event.SetCapital(130))
        assertFalse(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
    }
}
