package io.legado.app.core.host.readingapotheca

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读货栈状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingapothecaHostTest {

    @Test
    fun `fresh host starts empty with zero access and no dusty`() {
        val h = ReadingapothecaHost()
        assertEquals(ReadingapothecaStage.Empty, h.stage)
        assertEquals(0f, h.state.access, 1e-4f)
        assertFalse(h.state.dusty)
    }

    @Test
    fun `set tiers seeds condition and lands ready`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        assertEquals(ReadingapothecaStage.Ready, h.stage)
        assertEquals(5, h.state.spec.binTiers)
    }

    @Test
    fun `standard tiers and chests compute mid access without dusty`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        // (10-5)/9×0.5 + (200-100)/200×0.5 ≈ 0.27778 + 0.25 = 0.52778，不判积尘。
        assertEquals(0.52778f, h.state.access, 1e-3f)
        assertFalse(h.state.dusty)
        assertEquals(ReadingapothecaStage.Ready, h.stage)
    }

    @Test
    fun `tiers below one clamps to one and above ten clamps to ten`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(0))
        assertEquals(1, h.state.spec.binTiers)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingapothecaEvent.SetTiers(11))
        assertEquals(10, h.state.spec.binTiers)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `chests below zero clamps to zero and above two hundred clamps to two hundred`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(-5))
        assertEquals(0, h.state.spec.chestCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingapothecaEvent.SetChests(250))
        assertEquals(200, h.state.spec.chestCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `overfull chests marks dusty and degrades`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(180))
        assertTrue(h.state.dusty)
        assertEquals(1, h.stats.dustyCount)
        assertEquals(ReadingapothecaMark.DUSTY, h.lastMark)
        assertEquals(ReadingapothecaStage.Degraded, h.stage)
    }

    @Test
    fun `chests exactly one fifty does not dust`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(150))
        // 严格大于 150 才判积尘，临界值 150 不判。
        assertFalse(h.state.dusty)
    }

    @Test
    fun `tier event reads back dusty without double counting`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(180))
        h.dispatch(ReadingapothecaEvent.SetTiers(6))
        assertTrue(h.state.dusty)
        assertEquals(1, h.stats.dustyCount)
        assertEquals(ReadingapothecaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `access never exceeds one at best end`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(1))
        h.dispatch(ReadingapothecaEvent.SetChests(0))
        assertEquals(1f, h.state.access, 1e-4f)
        assertTrue(h.state.access <= 1f)
    }

    @Test
    fun `access never drops below zero at worst end`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(10))
        h.dispatch(ReadingapothecaEvent.SetChests(200))
        assertEquals(0f, h.state.access, 1e-4f)
        assertTrue(h.state.access >= 0f)
    }

    @Test
    fun `repeating same tiers and chests is idempotent`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingapothecaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.52778f, h.state.access, 1e-3f)
    }

    @Test
    fun `set chests before tiers is rejected and stays empty`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        assertEquals(ReadingapothecaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingapothecaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        h.dispatch(ReadingapothecaEvent.Reset)
        assertEquals(ReadingapothecaStage.Empty, h.stage)
        assertEquals(0f, h.state.access, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(0))
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        assertEquals(ReadingapothecaStage.Degraded, h.stage)
        assertEquals(5, h.state.spec.binTiers)
    }

    @Test
    fun `four stage enum contract covers ready degraded empty failed`() {
        val stages = ReadingapothecaStage.values().toList()
        assertTrue(stages.contains(ReadingapothecaStage.Ready))
        assertTrue(stages.contains(ReadingapothecaStage.Degraded))
        assertTrue(stages.contains(ReadingapothecaStage.Empty))
        assertTrue(stages.contains(ReadingapothecaStage.Failed))
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(0))
        h.dispatch(ReadingapothecaEvent.SetTiers(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingapothecaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `dusty clears when chests reduced`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(180))
        assertTrue(h.state.dusty)
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        assertFalse(h.state.dusty)
        assertEquals(1, h.stats.dustyCount)
        assertEquals(0.52778f, h.state.access, 1e-3f)
        assertEquals(ReadingapothecaStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingapothecaHost()
        h.dispatch(ReadingapothecaEvent.SetTiers(5))
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        h.dispatch(ReadingapothecaEvent.SetChests(100))
        assertEquals(3, h.stats.eventTotal)
    }
}
