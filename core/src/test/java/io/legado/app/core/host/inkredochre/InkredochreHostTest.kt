package io.legado.app.core.host.inkredochre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 红赭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkredochreHostTest {

    @Test
    fun `fresh host starts empty with zero brick red and no darkened`() {
        val h = InkredochreHost()
        assertEquals(InkredochreStage.Empty, h.stage)
        assertEquals(0f, h.state.brickRed, 1e-4f)
        assertFalse(h.state.darkened)
        assertEquals(0f, h.state.spec.ironContent, 1e-4f)
        assertEquals(0, h.state.spec.finenessPct)
    }

    @Test
    fun `set iron seeds condition and lands ready`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        assertEquals(InkredochreStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.ironContent, 1e-4f)
    }

    @Test
    fun `standard iron and fine compute brick red without darkened`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(50))
        // 0.5×0.7 + 50/100×0.3 = 0.35 + 0.15 = 0.5，细度 50 不判发暗。
        assertEquals(0.5f, h.state.brickRed, 1e-3f)
        assertFalse(h.state.darkened)
        assertEquals(InkredochreStage.Ready, h.stage)
    }

    @Test
    fun `iron below zero clamps to zero and above one clamps to one`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironContent, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkredochreEvent.SetIron(1.5f))
        assertEquals(1f, h.state.spec.ironContent, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `fine below zero clamps to zero and above hundred clamps to hundred`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(-1))
        assertEquals(0, h.state.spec.finenessPct)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkredochreEvent.SetFine(120))
        assertEquals(100, h.state.spec.finenessPct)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low fine marks darkened and degrades`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(10))
        assertTrue(h.state.darkened)
        assertEquals(1, h.stats.darkenedCount)
        assertEquals(InkredochreMark.DARKENED, h.lastMark)
        assertEquals(InkredochreStage.Degraded, h.stage)
    }

    @Test
    fun `fine exactly twenty does not darkened`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(20))
        // 严格小于 20 才判发暗，临界值 20 不判。
        assertFalse(h.state.darkened)
    }

    @Test
    fun `fine nineteen darkened`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(19))
        assertTrue(h.state.darkened)
    }

    @Test
    fun `iron event reads back darkened without double counting`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(10))
        h.dispatch(InkredochreEvent.SetIron(0.6f))
        assertTrue(h.state.darkened)
        assertEquals(1, h.stats.darkenedCount)
        assertEquals(InkredochreMark.PLAIN, h.lastMark)
    }

    @Test
    fun `brick red reaches one at full iron and fine hundred`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(1f))
        h.dispatch(InkredochreEvent.SetFine(100))
        assertEquals(1f, h.state.brickRed, 1e-4f)
        assertTrue(h.state.brickRed <= 1f)
    }

    @Test
    fun `brick red stays zero at bare iron and zero fine`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0f))
        h.dispatch(InkredochreEvent.SetFine(0))
        assertEquals(0f, h.state.brickRed, 1e-4f)
        assertTrue(h.state.brickRed >= 0f)
    }

    @Test
    fun `repeating same iron and fine is idempotent`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(50))
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(50))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkredochreMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.brickRed, 1e-3f)
    }

    @Test
    fun `set fine before iron is rejected and stays empty`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetFine(50))
        assertEquals(InkredochreStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkredochreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan iron enters failed and later events are rejected`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(Float.NaN))
        assertEquals(InkredochreStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkredochreEvent.SetFine(50))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkredochreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite iron enters failed`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(InkredochreStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        h.dispatch(InkredochreEvent.SetFine(50))
        h.dispatch(InkredochreEvent.Reset)
        assertEquals(InkredochreStage.Empty, h.stage)
        assertEquals(0f, h.state.brickRed, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(-0.2f))
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        assertEquals(InkredochreStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.ironContent, 1e-4f)
    }

    @Test
    fun `clamped low fine still reads darkened`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(0.5f))
        // 原始 -5 夹回下限 0，0 < 20 仍判发暗；钳制与发暗两条判定独立。
        h.dispatch(InkredochreEvent.SetFine(-5))
        assertEquals(0, h.state.spec.finenessPct)
        assertTrue(h.state.darkened)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.darkenedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(-0.2f))
        h.dispatch(InkredochreEvent.SetIron(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkredochreStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names iron field 用例应产出 reason" }
        assertTrue(reason.contains("含铁量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkredochreHost()
        h.dispatch(InkredochreEvent.SetIron(Float.POSITIVE_INFINITY))
        h.dispatch(InkredochreEvent.Reset)
        assertEquals(InkredochreStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkredochreMark.PLAIN, h.lastMark)
    }
}
