package io.legado.app.core.host.shelfanthemion5

import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Event
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Host
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Mark
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Stage
import io.legado.app.core.host.shelfanthemion5.Shelfanthemion5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花叶饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfanthemion5HostTest {

    @Test
    fun `fresh host starts empty with zero bloom and not waxy`() {
        val h = Shelfanthemion5Host()
        assertEquals(Shelfanthemion5Stage.Empty, h.stage)
        assertEquals(0f, h.state.bloom, 1e-6f)
        assertFalse(h.state.waxy)
    }

    @Test
    fun `set petals lands ready with configured petals`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        assertEquals(Shelfanthemion5Stage.Ready, h.stage)
        assertEquals(11, h.state.spec.petals)
    }

    @Test
    fun `full petals and full ridge computes full bloom`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(18))
        h.dispatch(Shelfanthemion5Event.SetRidge(90))
        assertEquals(1f, h.state.bloom, 1e-6f)
        // 判据④：棱线 90>72 判 waxy 置 degraded（主件 Shelfanthemion5Host.kt:176、184-185），stage 落 Degraded。
        assertEquals(Shelfanthemion5Stage.Degraded, h.stage)
    }

    @Test
    fun `low petals and low ridge computes low bloom`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(4))
        h.dispatch(Shelfanthemion5Event.SetRidge(10))
        assertEquals(0.1722f, h.state.bloom, 1e-3f)
    }

    @Test
    fun `mid values compute mid bloom`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        h.dispatch(Shelfanthemion5Event.SetRidge(50))
        assertEquals(0.5861f, h.state.bloom, 1e-3f)
    }

    @Test
    fun `petals below four and above eighteen both clamp`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(-2))
        assertEquals(4, h.state.spec.petals)
        h.dispatch(Shelfanthemion5Event.SetPetals(20))
        assertEquals(18, h.state.spec.petals)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfanthemion5Stage.Degraded, h.stage)
    }

    @Test
    fun `ridge below ten and above ninety both clamp`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        h.dispatch(Shelfanthemion5Event.SetRidge(5))
        assertEquals(10, h.state.spec.ridgeMm)
        h.dispatch(Shelfanthemion5Event.SetRidge(120))
        assertEquals(90, h.state.spec.ridgeMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ridge above seventy two marks waxy and counts`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        h.dispatch(Shelfanthemion5Event.SetRidge(75))
        assertTrue(h.state.waxy)
        assertEquals(1, h.stats.waxyCount)
        assertEquals(Shelfanthemion5Stage.Degraded, h.stage)
        assertEquals(Shelfanthemion5Mark.WAXY, h.lastMark)
    }

    @Test
    fun `ridge at seventy two stays not waxy`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        h.dispatch(Shelfanthemion5Event.SetRidge(72))
        assertFalse(h.state.waxy)
        assertEquals(0, h.stats.waxyCount)
    }

    @Test
    fun `repeated same petals is idempotent and state unchanged`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        val before = h.state.bloom
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfanthemion5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.bloom, 1e-6f)
        assertEquals(11, h.state.spec.petals)
    }

    @Test
    fun `repeated same ridge is idempotent`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(11))
        h.dispatch(Shelfanthemion5Event.SetRidge(50))
        h.dispatch(Shelfanthemion5Event.SetRidge(50))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(50, h.state.spec.ridgeMm)
    }

    @Test
    fun `ridge before petals is rejected and stays empty`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetRidge(50))
        assertEquals(Shelfanthemion5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfanthemion5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `petals alone does not misjudge waxy`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(18))
        assertFalse(h.state.waxy)
        assertEquals(10, h.state.spec.ridgeMm)
        assertEquals(0, h.stats.waxyCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(-2))
        h.dispatch(Shelfanthemion5Event.SetRidge(120))
        h.dispatch(Shelfanthemion5Event.Reset)
        assertEquals(Shelfanthemion5Stage.Empty, h.stage)
        assertEquals(4, h.state.spec.petals)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfanthemion5Host()
        h.dispatch(Shelfanthemion5Event.SetPetals(-2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfanthemion5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
