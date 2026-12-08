package io.legado.app.core.host.inkvein

import io.legado.app.core.host.inkvein.InkveinEvent
import io.legado.app.core.host.inkvein.InkveinHost
import io.legado.app.core.host.inkvein.InkveinMark
import io.legado.app.core.host.inkvein.InkveinStage
import io.legado.app.core.host.inkvein.InkveinStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨脉状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkveinHostTest {

    private fun hostWithSeed(seed: Int): InkveinHost {
        val h = InkveinHost()
        h.dispatch(InkveinEvent.SetSeed(seed))
        return h
    }

    @Test
    fun `fresh host is empty with unset seed and no veins`() {
        val h = InkveinHost()
        assertEquals(InkveinStage.Empty, h.stage)
        assertEquals(0, h.state.seed)
        assertTrue(h.state.veins.isEmpty())
    }

    @Test
    fun `positive seed lands ready with default density veins`() {
        val h = hostWithSeed(42)
        assertEquals(InkveinStage.Ready, h.stage)
        assertEquals(42, h.state.seed)
        assertEquals(6, h.state.veins.size)
    }

    @Test
    fun `negative seed wraps to absolute value and counts wrapped`() {
        val h = hostWithSeed(-17)
        assertEquals(17, h.state.seed)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(InkveinMark.WRAPPED, h.lastMark)
        assertEquals(InkveinStage.Degraded, h.stage)
    }

    @Test
    fun `zero seed falls back to one and counts invalid`() {
        val h = hostWithSeed(0)
        assertEquals(1, h.state.seed)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(InkveinMark.INVALID, h.lastMark)
        assertEquals(InkveinStage.Degraded, h.stage)
    }

    @Test
    fun `density clamps to one twelve both sides`() {
        val h = hostWithSeed(7)
        h.dispatch(InkveinEvent.SetDensity(0))
        assertEquals(1, h.state.veins.size)
        h.dispatch(InkveinEvent.SetDensity(99))
        assertEquals(12, h.state.veins.size)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `branches start at zero increment and stay below density`() {
        val h = hostWithSeed(11)
        h.dispatch(InkveinEvent.SetDensity(5))
        val branches = h.state.veins.map { it.branch }
        assertEquals(listOf(0, 1, 2, 3, 4), branches)
        assertTrue(branches.all { it < 5 })
    }

    @Test
    fun `every vein length stays within zero point one to one`() {
        val h = hostWithSeed(23)
        h.dispatch(InkveinEvent.SetDensity(12))
        assertTrue(h.state.veins.all { it.length >= 0.1f && it.length <= 1f })
    }

    @Test
    fun `same seed and density regenerates identical veins`() {
        val first = hostWithSeed(31)
        first.dispatch(InkveinEvent.SetDensity(8))
        val second = InkveinHost()
        second.dispatch(InkveinEvent.SetSeed(31))
        second.dispatch(InkveinEvent.SetDensity(8))
        assertEquals(first.state.veins, second.state.veins)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithSeed(-5)
        h.dispatch(InkveinEvent.Reset)
        assertEquals(InkveinStage.Empty, h.stage)
        assertTrue(h.state.veins.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `set density before seed keeps empty`() {
        val h = InkveinHost()
        h.dispatch(InkveinEvent.SetDensity(9))
        assertEquals(InkveinStage.Empty, h.stage)
        assertTrue(h.state.veins.isEmpty())
        h.dispatch(InkveinEvent.SetSeed(5))
        assertEquals(9, h.state.veins.size)
    }

    @Test
    fun `density twelve yields twelve veins with max branch eleven`() {
        val h = hostWithSeed(6)
        h.dispatch(InkveinEvent.SetDensity(12))
        assertEquals(12, h.state.veins.size)
        assertEquals(11, h.state.veins.last().branch)
    }

    @Test
    fun `negative seed matches its absolute positive counterpart`() {
        val negative = hostWithSeed(-29)
        val positive = hostWithSeed(29)
        assertEquals(positive.state.veins, negative.state.veins)
        assertEquals(positive.state.seed, negative.state.seed)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithSeed(0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = InkveinStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `density at lower and upper bounds stay plain`() {
        val h = hostWithSeed(7)
        h.dispatch(InkveinEvent.SetDensity(1))
        assertEquals(1, h.state.veins.size)
        h.dispatch(InkveinEvent.SetDensity(12))
        assertEquals(12, h.state.veins.size)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `reset clears seed and mark`() {
        val h = hostWithSeed(42)
        h.dispatch(InkveinEvent.Reset)
        assertEquals(0, h.state.seed)
        assertEquals(InkveinMark.PLAIN, h.lastMark)
        assertTrue(h.state.veins.isEmpty())
    }
}
