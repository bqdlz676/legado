package io.legado.app.core.host.shelfarmilla2

import io.legado.app.core.host.shelfarmilla2.ShelfArmilla2Host
import io.legado.app.core.host.shelfarmilla2.ShelfArmilla2Stats
import io.legado.app.core.host.shelfarmilla2.Shelfarmilla2Event
import io.legado.app.core.host.shelfarmilla2.Shelfarmilla2Mark
import io.legado.app.core.host.shelfarmilla2.Shelfarmilla2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfArmilla2HostTest {

    @Test
    fun `fresh host starts empty with zero bangle and not loose`() {
        val h = ShelfArmilla2Host()
        assertEquals(Shelfarmilla2Stage.Empty, h.stage)
        assertEquals(0f, h.state.bangle, 1e-6f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `set rings lands ready with configured rings`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        assertEquals(Shelfarmilla2Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.rings)
    }

    @Test
    fun `full rings and full band computes full bangle`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        h.dispatch(Shelfarmilla2Event.SetBand(72))
        assertEquals(1f, h.state.bangle, 1e-6f)
        assertEquals(Shelfarmilla2Stage.Ready, h.stage)
    }

    @Test
    fun `minimum rings and minimum band compute low bangle`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(1))
        h.dispatch(Shelfarmilla2Event.SetBand(12))
        assertEquals(0.1667f, h.state.bangle, 1e-3f)
    }

    @Test
    fun `mid values compute mid bangle`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(3))
        h.dispatch(Shelfarmilla2Event.SetBand(42))
        assertEquals(0.5458f, h.state.bangle, 1e-3f)
    }

    @Test
    fun `rings below one and above six both clamp`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(0))
        assertEquals(1, h.state.spec.rings)
        h.dispatch(Shelfarmilla2Event.SetRings(9))
        assertEquals(6, h.state.spec.rings)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfarmilla2Stage.Degraded, h.stage)
    }

    @Test
    fun `band below twelve and above seventy two both clamp`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        h.dispatch(Shelfarmilla2Event.SetBand(6))
        assertEquals(12, h.state.spec.bandMm)
        h.dispatch(Shelfarmilla2Event.SetBand(90))
        assertEquals(72, h.state.spec.bandMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow band marks loose and counts`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        h.dispatch(Shelfarmilla2Event.SetBand(20))
        assertTrue(h.state.loose)
        assertEquals(1, h.stats.looseCount)
        assertEquals(Shelfarmilla2Stage.Degraded, h.stage)
        assertEquals(Shelfarmilla2Mark.LOOSE, h.lastMark)
    }

    @Test
    fun `band at twenty four stays not loose`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        h.dispatch(Shelfarmilla2Event.SetBand(24))
        assertFalse(h.state.loose)
        assertEquals(0, h.stats.looseCount)
    }

    @Test
    fun `repeated same rings is idempotent and state unchanged`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        val before = h.state.bangle
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfarmilla2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.bangle, 1e-6f)
        assertEquals(6, h.state.spec.rings)
    }

    @Test
    fun `repeated same band is idempotent`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        h.dispatch(Shelfarmilla2Event.SetBand(42))
        h.dispatch(Shelfarmilla2Event.SetBand(42))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(42, h.state.spec.bandMm)
    }

    @Test
    fun `band before rings is rejected and stays empty`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetBand(42))
        assertEquals(Shelfarmilla2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfarmilla2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.bandMm)
    }

    @Test
    fun `loose is not judged before band setter succeeds`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        assertFalse(h.state.loose)
        assertEquals(0, h.stats.looseCount)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        val successBefore = h.stats.successCount
        h.dispatch(Shelfarmilla2Event.SetRings(6))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetBand(42))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(0))
        h.dispatch(Shelfarmilla2Event.SetBand(6))
        h.dispatch(Shelfarmilla2Event.Reset)
        assertEquals(Shelfarmilla2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.rings)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfArmilla2Host()
        h.dispatch(Shelfarmilla2Event.SetRings(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfArmilla2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
