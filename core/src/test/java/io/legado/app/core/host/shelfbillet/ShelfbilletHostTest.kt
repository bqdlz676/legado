package io.legado.app.core.host.shelfbillet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线脚条状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbilletHostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and no broken`() {
        val h = ShelfbilletHost()
        assertEquals(ShelfbilletStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.broken)
        assertEquals(4, h.state.spec.billetCount)
        assertEquals(5f, h.state.spec.spacingMm, 1e-4f)
    }

    @Test
    fun `set count seeds condition and lands ready`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        assertEquals(ShelfbilletStage.Ready, h.stage)
        assertEquals(20, h.state.spec.billetCount)
    }

    @Test
    fun `standard count and spacing compute rhythm without broken`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(30f))
        // 20/40×0.5 + 30/60×0.5 = 0.25 + 0.25 = 0.5，30mm 不判断续。
        assertEquals(0.5f, h.state.rhythm, 1e-3f)
        assertFalse(h.state.broken)
        assertEquals(ShelfbilletStage.Ready, h.stage)
    }

    @Test
    fun `count below four clamps to four and above forty clamps to forty`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(3))
        assertEquals(4, h.state.spec.billetCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfbilletEvent.SetCount(60))
        assertEquals(40, h.state.spec.billetCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `spacing below five clamps to five and above sixty clamps to sixty`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(2f))
        assertEquals(5f, h.state.spec.spacingMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfbilletEvent.SetSpacing(90f))
        assertEquals(60f, h.state.spec.spacingMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low spacing marks broken and degrades`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(6f))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfbilletMark.BROKEN, h.lastMark)
        assertEquals(ShelfbilletStage.Degraded, h.stage)
    }

    @Test
    fun `spacing exactly eight does not broken`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(8f))
        // 严格小于 8 才判断续，临界值 8 不判。
        assertFalse(h.state.broken)
    }

    @Test
    fun `spacing seven broken`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(7f))
        assertTrue(h.state.broken)
    }

    @Test
    fun `count event reads back broken without double counting`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(6f))
        h.dispatch(ShelfbilletEvent.SetCount(22))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfbilletMark.PLAIN, h.lastMark)
    }

    @Test
    fun `rhythm reaches one at full count and widest spacing`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(40))
        h.dispatch(ShelfbilletEvent.SetSpacing(60f))
        assertEquals(1f, h.state.rhythm, 1e-4f)
        assertTrue(h.state.rhythm <= 1f)
    }

    @Test
    fun `rhythm stays low at bare count and narrowest spacing`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(4))
        h.dispatch(ShelfbilletEvent.SetSpacing(5f))
        // 4/40×0.5 + 5/60×0.5 ≈ 0.05 + 0.0417。
        assertEquals(0.0917f, h.state.rhythm, 1e-3f)
        assertTrue(h.state.rhythm >= 0f)
    }

    @Test
    fun `repeating same count and spacing is idempotent`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(30f))
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(30f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfbilletMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.rhythm, 1e-3f)
    }

    @Test
    fun `set spacing before count is rejected and stays empty`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetSpacing(30f))
        assertEquals(ShelfbilletStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbilletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan spacing enters failed and later events are rejected`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetSpacing(Float.NaN))
        assertEquals(ShelfbilletStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfbilletEvent.SetCount(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbilletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite spacing enters failed`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetSpacing(Float.POSITIVE_INFINITY))
        assertEquals(ShelfbilletStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        h.dispatch(ShelfbilletEvent.SetSpacing(30f))
        h.dispatch(ShelfbilletEvent.Reset)
        assertEquals(ShelfbilletStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(-1))
        h.dispatch(ShelfbilletEvent.SetCount(20))
        assertEquals(ShelfbilletStage.Degraded, h.stage)
        assertEquals(20, h.state.spec.billetCount)
    }

    @Test
    fun `clamped low spacing still reads broken`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(20))
        // 原始 2mm 夹回下限 5，5 < 8 仍判断续；钳制与断续两条判定独立。
        h.dispatch(ShelfbilletEvent.SetSpacing(2f))
        assertEquals(5f, h.state.spec.spacingMm, 1e-4f)
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.brokenCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbilletHost()
        h.dispatch(ShelfbilletEvent.SetCount(-1))
        h.dispatch(ShelfbilletEvent.SetCount(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfbilletStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
