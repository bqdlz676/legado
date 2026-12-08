package io.legado.app.core.host.shelfechinus2

import io.legado.app.core.host.shelfechinus2.Shelfechinus2Event
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Host
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Mark
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Stage
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱头垫状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfechinus2HostTest {

    @Test
    fun `fresh host starts empty with zero cushion and not bulbous`() {
        val h = Shelfechinus2Host()
        assertEquals(Shelfechinus2Stage.Empty, h.stage)
        assertEquals(0f, h.state.cushion, 1e-6f)
        assertFalse(h.state.bulbous)
    }

    @Test
    fun `set lobes lands ready with configured lobes`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        assertEquals(Shelfechinus2Stage.Ready, h.stage)
        assertEquals(12, h.state.spec.lobes)
    }

    @Test
    fun `full lobes and full flare computes full cushion`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(20))
        h.dispatch(Shelfechinus2Event.SetFlare(90))
        assertEquals(1f, h.state.cushion, 1e-6f)
        // 判据④：flare 90>70 判 bulbous 置 degraded（主件 Shelfechinus2Host.kt:139、147-148），stage 落 Degraded。
        assertEquals(Shelfechinus2Stage.Degraded, h.stage)
    }

    @Test
    fun `min lobes and min flare computes low cushion`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(4))
        h.dispatch(Shelfechinus2Event.SetFlare(5))
        assertEquals(0.1206f, h.state.cushion, 1e-3f)
    }

    @Test
    fun `mid lobes and mid flare computes mid cushion`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(47))
        assertEquals(0.5572f, h.state.cushion, 1e-3f)
    }

    @Test
    fun `lobes below four and above twenty both clamp`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(2))
        assertEquals(4, h.state.spec.lobes)
        h.dispatch(Shelfechinus2Event.SetLobes(25))
        assertEquals(20, h.state.spec.lobes)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfechinus2Stage.Degraded, h.stage)
    }

    @Test
    fun `flare below five and above ninety both clamp`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(3))
        assertEquals(5, h.state.spec.flareMm)
        h.dispatch(Shelfechinus2Event.SetFlare(100))
        assertEquals(90, h.state.spec.flareMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `flare seventy five marks bulbous and counts`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(75))
        assertTrue(h.state.bulbous)
        assertEquals(1, h.stats.bulbousCount)
        assertEquals(Shelfechinus2Stage.Degraded, h.stage)
        assertEquals(Shelfechinus2Mark.BULBOUS, h.lastMark)
    }

    @Test
    fun `flare seventy stays not bulbous`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(70))
        assertFalse(h.state.bulbous)
        assertEquals(0, h.stats.bulbousCount)
    }

    @Test
    fun `repeated same lobes is idempotent and state unchanged`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(47))
        val before = h.state.cushion
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfechinus2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.cushion, 1e-6f)
        assertEquals(12, h.state.spec.lobes)
    }

    @Test
    fun `repeated same flare is idempotent`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(47))
        h.dispatch(Shelfechinus2Event.SetFlare(47))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(47, h.state.spec.flareMm)
    }

    @Test
    fun `flare before lobes is rejected and stays empty`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetFlare(47))
        assertEquals(Shelfechinus2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfechinus2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(2))
        h.dispatch(Shelfechinus2Event.SetFlare(100))
        h.dispatch(Shelfechinus2Event.Reset)
        assertEquals(Shelfechinus2Stage.Empty, h.stage)
        assertEquals(4, h.state.spec.lobes)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfechinus2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `remaining bulbous on lobes event does not increment count again`() {
        val h = Shelfechinus2Host()
        h.dispatch(Shelfechinus2Event.SetLobes(12))
        h.dispatch(Shelfechinus2Event.SetFlare(75))
        assertEquals(1, h.stats.bulbousCount)
        h.dispatch(Shelfechinus2Event.SetLobes(16))
        assertEquals(1, h.stats.bulbousCount)
        assertTrue(h.state.bulbous)
    }
}
