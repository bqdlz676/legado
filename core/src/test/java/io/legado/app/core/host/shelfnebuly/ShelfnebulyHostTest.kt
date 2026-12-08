package io.legado.app.core.host.shelfnebuly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 波浪饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfnebulyHostTest {

    @Test
    fun `fresh host starts empty with zero undulation and no broken`() {
        val h = ShelfnebulyHost()
        assertEquals(ShelfnebulyStage.Empty, h.stage)
        assertEquals(0f, h.state.undulation, 1e-4f)
        assertFalse(h.state.broken)
    }

    @Test
    fun `set crests seeds condition and lands ready`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        assertEquals(ShelfnebulyStage.Ready, h.stage)
        assertEquals(20, h.state.spec.crestCount)
    }

    @Test
    fun `standard crests and asymmetry compute half undulation without broken`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.5f))
        // 20/40×0.6 + (1-0.5)×0.4 = 0.3 + 0.2 = 0.5，不判断续。
        assertEquals(0.5f, h.state.undulation, 1e-4f)
        assertFalse(h.state.broken)
        assertEquals(ShelfnebulyStage.Ready, h.stage)
    }

    @Test
    fun `crests below two clamps to two and above forty clamps to forty`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(-1))
        assertEquals(2, h.state.spec.crestCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfnebulyEvent.SetCrests(50))
        assertEquals(40, h.state.spec.crestCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `asymmetry below zero clamps to zero and above one clamps to one`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(-0.2f))
        assertEquals(0f, h.state.spec.asymmetry, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(1.5f))
        assertEquals(1f, h.state.spec.asymmetry, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high asymmetry marks broken and degrades`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.9f))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfnebulyMark.BROKEN, h.lastMark)
        assertEquals(ShelfnebulyStage.Degraded, h.stage)
    }

    @Test
    fun `asymmetry exactly eighty does not break`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.8f))
        // 严格大于 0.8 才判断续，临界值 0.8 不判。
        assertFalse(h.state.broken)
    }

    @Test
    fun `crest event reads back broken without double counting`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.9f))
        h.dispatch(ShelfnebulyEvent.SetCrests(30))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfnebulyMark.PLAIN, h.lastMark)
    }

    @Test
    fun `undulation never exceeds one even at full crests and zero asymmetry`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(40))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0f))
        assertEquals(1f, h.state.undulation, 1e-4f)
        assertTrue(h.state.undulation <= 1f)
    }

    @Test
    fun `undulation stays within zero to one at worst end`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(2))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(1f))
        assertTrue(h.state.undulation >= 0f)
        assertTrue(h.state.undulation <= 1f)
    }

    @Test
    fun `repeating same crests and asymmetry is idempotent`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.5f))
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfnebulyMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.undulation, 1e-4f)
    }

    @Test
    fun `set asymmetry before crests is rejected and stays empty`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.5f))
        assertEquals(ShelfnebulyStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnebulyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan asymmetry enters failed and later events are rejected`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(Float.NaN))
        assertEquals(ShelfnebulyStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfnebulyEvent.SetCrests(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnebulyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite asymmetry enters failed`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(Float.POSITIVE_INFINITY))
        assertEquals(ShelfnebulyStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(0.5f))
        h.dispatch(ShelfnebulyEvent.Reset)
        assertEquals(ShelfnebulyStage.Empty, h.stage)
        assertEquals(0f, h.state.undulation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(-1))
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        assertEquals(ShelfnebulyStage.Degraded, h.stage)
        assertEquals(20, h.state.spec.crestCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(-1))
        h.dispatch(ShelfnebulyEvent.SetCrests(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfnebulyStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：波峰数等于下限 2 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `crests equal lower bound clamps neither`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(2))
        assertEquals(2, h.state.spec.crestCount)
        assertEquals(ShelfnebulyMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：非对称系数等于上限 1 不钳制，回读系数，不计 clamped。
    @Test
    fun `asymmetry equal upper bound clamps neither`() {
        val h = ShelfnebulyHost()
        h.dispatch(ShelfnebulyEvent.SetCrests(20))
        h.dispatch(ShelfnebulyEvent.SetAsymmetry(1f))
        assertEquals(1f, h.state.spec.asymmetry, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
