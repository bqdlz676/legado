package io.legado.app.core.host.inkheliotrope2

import io.legado.app.core.host.inkheliotrope2.InkHeliotrope2Host
import io.legado.app.core.host.inkheliotrope2.InkHeliotrope2Stats
import io.legado.app.core.host.inkheliotrope2.Inkheliotrope2Event
import io.legado.app.core.host.inkheliotrope2.Inkheliotrope2Mark
import io.legado.app.core.host.inkheliotrope2.Inkheliotrope2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 天芥紫状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkHeliotrope2HostTest {

    @Test
    fun `fresh host starts empty with zero lilac and not washed`() {
        val h = InkHeliotrope2Host()
        assertEquals(Inkheliotrope2Stage.Empty, h.stage)
        assertEquals(0f, h.state.lilac, 1e-6f)
        assertFalse(h.state.washed)
    }

    @Test
    fun `set petals lands ready with configured petals`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        assertEquals(Inkheliotrope2Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.petals)
    }

    @Test
    fun `full petals and full magenta compute full lilac`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(16))
        h.dispatch(Inkheliotrope2Event.SetMagenta(1f))
        assertEquals(1f, h.state.lilac, 1e-6f)
        // magentaRatio=1 > 0.85 washed 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkheliotrope2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero petals and zero magenta compute zero lilac`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(0))
        h.dispatch(Inkheliotrope2Event.SetMagenta(0f))
        assertEquals(0f, h.state.lilac, 1e-6f)
    }

    @Test
    fun `mid values compute half lilac`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.5f))
        assertEquals(0.5f, h.state.lilac, 1e-6f)
    }

    @Test
    fun `petals below zero and above sixteen both clamp`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(-1))
        assertEquals(0, h.state.spec.petals)
        h.dispatch(Inkheliotrope2Event.SetPetals(20))
        assertEquals(16, h.state.spec.petals)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkheliotrope2Stage.Degraded, h.stage)
    }

    @Test
    fun `magenta below zero and above one both clamp`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(-0.2f))
        assertEquals(0f, h.state.spec.magentaRatio, 1e-6f)
        h.dispatch(Inkheliotrope2Event.SetMagenta(1.2f))
        assertEquals(1f, h.state.spec.magentaRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy magenta marks washed and counts`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.9f))
        assertTrue(h.state.washed)
        assertEquals(1, h.stats.washedCount)
        assertEquals(Inkheliotrope2Stage.Degraded, h.stage)
        assertEquals(Inkheliotrope2Mark.WASHED, h.lastMark)
    }

    @Test
    fun `magenta at eighty five stays not washed`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.85f))
        assertFalse(h.state.washed)
        assertEquals(0, h.stats.washedCount)
    }

    @Test
    fun `repeated same petals is idempotent and state unchanged`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        val before = h.state.lilac
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkheliotrope2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.lilac, 1e-6f)
        assertEquals(8, h.state.spec.petals)
    }

    @Test
    fun `repeated same magenta is idempotent`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.5f))
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.magentaRatio, 1e-6f)
    }

    @Test
    fun `magenta before petals is rejected and stays empty`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.5f))
        assertEquals(Inkheliotrope2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkheliotrope2Mark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.magentaRatio, 1e-6f)
    }

    @Test
    fun `washed is not judged before magenta setter succeeds`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        assertFalse(h.state.washed)
        assertEquals(0, h.stats.washedCount)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        val successBefore = h.stats.successCount
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetMagenta(0.5f))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `nan magenta fails the host`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(Float.NaN))
        assertEquals(Inkheliotrope2Stage.Failed, h.stage)
        assertEquals(Inkheliotrope2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `nan magenta in empty state fails before rejection`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetMagenta(Float.NaN))
        assertEquals(Inkheliotrope2Stage.Failed, h.stage)
        assertEquals(Inkheliotrope2Mark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `infinite magenta fails the host`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(Float.POSITIVE_INFINITY))
        assertEquals(Inkheliotrope2Stage.Failed, h.stage)
        assertEquals(Inkheliotrope2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(Float.NaN))
        h.dispatch(Inkheliotrope2Event.SetPetals(3))
        assertEquals(Inkheliotrope2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkheliotrope2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(-1))
        h.dispatch(Inkheliotrope2Event.SetMagenta(1.2f))
        h.dispatch(Inkheliotrope2Event.Reset)
        assertEquals(Inkheliotrope2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.petals)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkHeliotrope2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names magenta field`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(Float.NaN))
        assertTrue(h.reason!!.contains("品红比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkHeliotrope2Host()
        h.dispatch(Inkheliotrope2Event.SetPetals(8))
        h.dispatch(Inkheliotrope2Event.SetMagenta(Float.POSITIVE_INFINITY))
        h.dispatch(Inkheliotrope2Event.Reset)
        assertEquals(Inkheliotrope2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkheliotrope2Mark.PLAIN, h.lastMark)
    }
}
