package io.legado.app.core.host.shelfmutule5

import io.legado.app.core.host.shelfmutule5.Shelfmutule5Event
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Host
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Mark
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Stage
import io.legado.app.core.host.shelfmutule5.Shelfmutule5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐底托块状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfmutule5HostTest {

    @Test
    fun `fresh host starts empty with zero relief and not crowded`() {
        val h = Shelfmutule5Host()
        assertEquals(Shelfmutule5Stage.Empty, h.stage)
        assertEquals(0f, h.state.relief, 1e-6f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `set block lands ready with configured block`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        assertEquals(Shelfmutule5Stage.Ready, h.stage)
        assertEquals(70, h.state.spec.blockMm)
    }

    @Test
    fun `full block and full guttae computes full relief`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(140))
        h.dispatch(Shelfmutule5Event.SetGuttae(18))
        // relief = 140/140×0.5 + 18/18×0.5 = 1.0；但钉数 18>拥挤闸门 15 判 crowded，整态 Degraded。
        assertEquals(1f, h.state.relief, 1e-6f)
        assertEquals(Shelfmutule5Stage.Degraded, h.stage)
    }

    @Test
    fun `min block and min guttae computes low relief`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(20))
        h.dispatch(Shelfmutule5Event.SetGuttae(3))
        assertEquals(0.1547f, h.state.relief, 1e-3f)
    }

    @Test
    fun `mid values compute half relief`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(9))
        assertEquals(0.5f, h.state.relief, 1e-6f)
    }

    @Test
    fun `block below twenty and above one forty both clamp`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(10))
        assertEquals(20, h.state.spec.blockMm)
        h.dispatch(Shelfmutule5Event.SetBlock(200))
        assertEquals(140, h.state.spec.blockMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfmutule5Stage.Degraded, h.stage)
    }

    @Test
    fun `guttae below three and above eighteen both clamp`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(0))
        assertEquals(3, h.state.spec.guttae)
        h.dispatch(Shelfmutule5Event.SetGuttae(19))
        assertEquals(18, h.state.spec.guttae)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `guttae above fifteen marks crowded and counts`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(16))
        assertTrue(h.state.crowded)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(Shelfmutule5Stage.Degraded, h.stage)
        assertEquals(Shelfmutule5Mark.CROWDED, h.lastMark)
    }

    @Test
    fun `re-issuing block after crowd does not double count`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(16))
        assertEquals(1, h.stats.crowdedCount)
        // 同态再发托深：拥挤仍成立，托深事件只回读，计数不再增加。
        h.dispatch(Shelfmutule5Event.SetBlock(60))
        assertTrue(h.state.crowded)
        assertEquals(1, h.stats.crowdedCount)
    }

    @Test
    fun `guttae at fifteen stays not crowded`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(15))
        assertFalse(h.state.crowded)
        assertEquals(0, h.stats.crowdedCount)
    }

    @Test
    fun `repeated same block is idempotent`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(9))
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfmutule5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(70, h.state.spec.blockMm)
    }

    @Test
    fun `repeated same guttae is idempotent`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(70))
        h.dispatch(Shelfmutule5Event.SetGuttae(9))
        h.dispatch(Shelfmutule5Event.SetGuttae(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(9, h.state.spec.guttae)
    }

    @Test
    fun `guttae before block is rejected and stays empty`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetGuttae(9))
        assertEquals(Shelfmutule5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfmutule5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(10))
        h.dispatch(Shelfmutule5Event.SetGuttae(19))
        h.dispatch(Shelfmutule5Event.Reset)
        assertEquals(Shelfmutule5Stage.Empty, h.stage)
        assertEquals(20, h.state.spec.blockMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfmutule5Host()
        h.dispatch(Shelfmutule5Event.SetBlock(10))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfmutule5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
