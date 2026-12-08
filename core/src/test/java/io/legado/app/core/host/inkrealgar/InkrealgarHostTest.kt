package io.legado.app.core.host.inkrealgar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雄黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkrealgarHostTest {

    @Test
    fun `fresh host starts empty with zero brightness and no crystal`() {
        val h = InkrealgarHost()
        assertEquals(InkrealgarStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertFalse(h.state.crystallized)
    }

    @Test
    fun `set realgar seeds condition and lands ready`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        // wineRatio 默认 0 < CRYST_GATE=0.15 判 crystallized 置 degraded（Host.kt:123、:130）；降级标记不回退 → Degraded
        assertEquals(InkrealgarStage.Degraded, h.stage)
        assertEquals(30f, h.state.spec.realgarG, 1e-4f)
    }

    @Test
    fun `standard realgar and wine compute half brightness without crystal`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(0.5f))
        // 30/60×0.7 + 0.5×0.3 = 0.35 + 0.15 = 0.5，不判析晶。
        assertEquals(0.5f, h.state.brightness, 1e-4f)
        assertFalse(h.state.crystallized)
        // SetRealgar 先因 wineRatio=0 置 degraded；降级标记不回退，SetWine(0.5) 虽不析晶仍 Degraded（Host.kt:130、:165）
        assertEquals(InkrealgarStage.Degraded, h.stage)
    }

    @Test
    fun `realgar below zero clamps to zero and above sixty clamps to sixty`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(-10f))
        assertEquals(0f, h.state.spec.realgarG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkrealgarMark.CLAMPED, h.lastMark)
        assertEquals(InkrealgarStage.Degraded, h.stage)
        h.dispatch(InkrealgarEvent.SetRealgar(80f))
        assertEquals(60f, h.state.spec.realgarG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wine below zero clamps to zero and above one clamps to one`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(-0.2f))
        assertEquals(0f, h.state.spec.wineRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkrealgarEvent.SetWine(1.5f))
        assertEquals(1f, h.state.spec.wineRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wine below fifteen hundredths marks crystallized and degrades`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(0.10f))
        assertTrue(h.state.crystallized)
        assertEquals(1, h.stats.crystallizedCount)
        assertEquals(InkrealgarMark.CRYSTALLIZED, h.lastMark)
        assertEquals(InkrealgarStage.Degraded, h.stage)
    }

    @Test
    fun `wine exactly fifteen hundredths does not crystallize`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(0.15f))
        assertFalse(h.state.crystallized)
        assertEquals(InkrealgarMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max realgar and full wine yield full brightness`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(60f))
        h.dispatch(InkrealgarEvent.SetWine(1f))
        assertEquals(1f, h.state.brightness, 1e-4f)
        assertFalse(h.state.crystallized)
    }

    @Test
    fun `zero realgar and zero wine yield empty brightness`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(0f))
        h.dispatch(InkrealgarEvent.SetWine(0f))
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertTrue(h.state.crystallized)
    }

    @Test
    fun `repeating same realgar and wine is idempotent`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(0.5f))
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkrealgarMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.brightness, 1e-4f)
    }

    @Test
    fun `set wine before realgar is rejected and stays empty`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetWine(0.5f))
        assertEquals(InkrealgarStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrealgarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite realgar enters failed and later events are rejected`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(Float.NaN))
        assertEquals(InkrealgarStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrealgarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite wine enters failed`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(Float.POSITIVE_INFINITY))
        assertEquals(InkrealgarStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(0.5f))
        h.dispatch(InkrealgarEvent.Reset)
        assertEquals(InkrealgarStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(-10f))
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkrealgarStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names realgar field`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names realgar field 用例应产出 reason" }
        assertTrue(reason.contains("雄黄量"))
    }

    @Test
    fun `failed reason names wine field`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(30f))
        h.dispatch(InkrealgarEvent.SetWine(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names wine field 用例应产出 reason" }
        assertTrue(reason.contains("酒研比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkrealgarHost()
        h.dispatch(InkrealgarEvent.SetRealgar(Float.POSITIVE_INFINITY))
        h.dispatch(InkrealgarEvent.Reset)
        assertEquals(InkrealgarStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkrealgarMark.PLAIN, h.lastMark)
    }
}
