package io.legado.app.core.host.inkmanganese

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锰黑状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmanganeseHostTest {

    @Test
    fun `fresh host starts empty with zero cool black and no caked`() {
        val h = InkmanganeseHost()
        assertEquals(InkmanganeseStage.Empty, h.stage)
        assertEquals(0f, h.state.coolBlack, 1e-4f)
        assertFalse(h.state.caked)
    }

    @Test
    fun `set ore seeds condition and lands ready`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        assertEquals(InkmanganeseStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.oreRatio, 1e-4f)
    }

    @Test
    fun `standard ore and bake compute cool black without caked`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(4))
        // 0.5×0.7 + 4/9×0.3 = 0.35 + 0.1333 = 0.4833；4 >= 8 不成立，不结块。
        assertEquals(0.4833f, h.state.coolBlack, 1e-3f)
        assertFalse(h.state.caked)
        assertEquals(InkmanganeseStage.Ready, h.stage)
    }

    @Test
    fun `ore below zero clamps to zero and above one clamps to one`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(-0.3f))
        assertEquals(0f, h.state.spec.oreRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkmanganeseEvent.SetOre(1.5f))
        assertEquals(1f, h.state.spec.oreRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `bake below zero clamps to zero and above nine clamps to nine`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(-2))
        assertEquals(0, h.state.spec.bakeStep)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkmanganeseEvent.SetBake(12))
        assertEquals(9, h.state.spec.bakeStep)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high bake marks caked and degrades`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(9))
        // 9 >= 8，判结块档。
        assertTrue(h.state.caked)
        assertEquals(1, h.stats.cakedCount)
        assertEquals(InkmanganeseMark.CAKED, h.lastMark)
        assertEquals(InkmanganeseStage.Degraded, h.stage)
    }

    @Test
    fun `bake seven does not cake and eight cakes on inclusive gate`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(7))
        // 大于等于 8 才结块，7 临界值不结块。
        assertFalse(h.state.caked)
        h.dispatch(InkmanganeseEvent.SetBake(8))
        assertTrue(h.state.caked)
    }

    @Test
    fun `ore event reads back caked without double counting`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(9))
        h.dispatch(InkmanganeseEvent.SetOre(0.6f))
        assertTrue(h.state.caked)
        assertEquals(1, h.stats.cakedCount)
        assertEquals(InkmanganeseMark.PLAIN, h.lastMark)
    }

    @Test
    fun `cool black never exceeds one even at full ore and top bake`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(1f))
        h.dispatch(InkmanganeseEvent.SetBake(9))
        assertTrue(h.state.coolBlack <= 1f)
        assertEquals(1f, h.state.coolBlack, 1e-4f)
    }

    @Test
    fun `repeating same ore and bake is idempotent`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(4))
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkmanganeseMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.4833f, h.state.coolBlack, 1e-3f)
    }

    @Test
    fun `bake before ore is rejected and stays empty`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetBake(4))
        assertEquals(InkmanganeseStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmanganeseMark.REJECTED, h.lastMark)
    }

    @Test
    fun `lowering bake out of gate clears caked flag but keeps degraded sticky`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(9))
        h.dispatch(InkmanganeseEvent.SetBake(3))
        assertFalse(h.state.caked)
        assertEquals(InkmanganeseStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(4))
        h.dispatch(InkmanganeseEvent.Reset)
        assertEquals(InkmanganeseStage.Empty, h.stage)
        assertEquals(0f, h.state.coolBlack, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(-0.3f))
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        assertEquals(InkmanganeseStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.oreRatio, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        h.dispatch(InkmanganeseEvent.SetBake(4))
        h.dispatch(InkmanganeseEvent.SetOre(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkmanganeseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `nan ore drives host failed and later events rejected`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(Float.NaN))
        assertEquals(InkmanganeseStage.Failed, h.stage)
        assertEquals(InkmanganeseMark.INVALID, h.lastMark)
        h.dispatch(InkmanganeseEvent.SetBake(4))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names ore field`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(Float.NaN))
        assertTrue(h.reason!!.contains("锰矿"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmanganeseHost()
        h.dispatch(InkmanganeseEvent.SetOre(Float.POSITIVE_INFINITY))
        h.dispatch(InkmanganeseEvent.Reset)
        assertEquals(InkmanganeseStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmanganeseMark.PLAIN, h.lastMark)
    }
}
