package io.legado.app.core.host.inkazurite2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 石青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkazuriteHostTest {

    private fun fresh() = InkazuriteHost(AzuriteSpec(grindRatio = 0.5f, glueRatio = 0.5f))

    @Test
    fun `fresh host starts raw with seed saturation`() {
        val h = fresh()
        assertEquals(AzuriteStage.Raw, h.stage)
        assertEquals(0.5f, h.state.spec.grindRatio, 1e-4f)
        assertEquals(0.5f, h.state.spec.glueRatio, 1e-4f)
        assertTrue(h.state.settled)
    }

    @Test
    fun `grind below zero clamps to zero`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(-0.3f))
        assertEquals(0f, h.state.spec.grindRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grind above one clamps to one`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(1.6f))
        assertEquals(1f, h.state.spec.grindRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue below zero clamps to zero`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGlue(-0.15f))
        assertEquals(0f, h.state.spec.glueRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue above one clamps to one`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGlue(1.25f))
        assertEquals(1f, h.state.spec.glueRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `saturation follows grind and glue formula`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(0.8f))
        h.dispatch(InkazuriteEvent.SetGlue(0.6f))
        // 0.8×0.6 + 0.6×0.35 = 0.48 + 0.21 = 0.69
        assertEquals(0.69f, h.state.saturation, 1e-4f)
    }

    @Test
    fun `saturation stays within zero and one at extremes`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(1f))
        h.dispatch(InkazuriteEvent.SetGlue(1f))
        // 0.6 + 0.35 = 0.95，断言不越上界、不低于下界。
        assertTrue(h.state.saturation <= 1f)
        assertTrue(h.state.saturation >= 0f)
        assertEquals(0.95f, h.state.saturation, 1e-4f)
    }

    @Test
    fun `glue below two tenths settles false`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGlue(0.1f))
        assertFalse(h.state.settled)
    }

    @Test
    fun `glue at two tenths settles true`() {
        val h = fresh()
        // 闸门为严格小于 0.2，等于 0.2 不算未落稳（判据④边界）。
        h.dispatch(InkazuriteEvent.SetGlue(0.2f))
        assertTrue(h.state.settled)
    }

    @Test
    fun `settle above vivid gate lands vivid`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(1f))
        h.dispatch(InkazuriteEvent.SetGlue(0.6f))
        h.dispatch(InkazuriteEvent.Settle)
        assertEquals(AzuriteStage.Vivid, h.stage)
        assertEquals(AzuriteMark.VIVID, h.lastMark)
        assertEquals(1, h.stats.vividCount)
    }

    @Test
    fun `settle below vivid gate stays ground`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(0.5f))
        h.dispatch(InkazuriteEvent.SetGlue(0.2f))
        h.dispatch(InkazuriteEvent.Settle)
        assertEquals(AzuriteStage.Ground, h.stage)
        assertFalse(h.state.saturation > 0.7f)
    }

    @Test
    fun `repeating same grind and glue is idempotent`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(0.4f))
        h.dispatch(InkazuriteEvent.SetGlue(0.3f))
        h.dispatch(InkazuriteEvent.SetGrind(0.4f))
        h.dispatch(InkazuriteEvent.SetGlue(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(AzuriteMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeating settle is idempotent`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(1f))
        h.dispatch(InkazuriteEvent.SetGlue(0.6f))
        h.dispatch(InkazuriteEvent.Settle)
        h.dispatch(InkazuriteEvent.Settle)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(AzuriteMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `stage path covers raw ground vivid reset`() {
        val h = fresh()
        assertEquals(AzuriteStage.Raw, h.stage)
        h.dispatch(InkazuriteEvent.SetGrind(0.8f))
        assertEquals(AzuriteStage.Ground, h.stage)
        h.dispatch(InkazuriteEvent.SetGlue(0.6f))
        h.dispatch(InkazuriteEvent.Settle)
        assertEquals(AzuriteStage.Vivid, h.stage)
        h.dispatch(InkazuriteEvent.Reset)
        assertEquals(AzuriteStage.Reset, h.stage)
    }

    @Test
    fun `non finite grind is invalid and leaves state unchanged`() {
        val h = fresh()
        val before = h.state.saturation
        h.dispatch(InkazuriteEvent.SetGrind(Float.POSITIVE_INFINITY))
        assertEquals(AzuriteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.saturation, 1e-4f)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(0.9f))
        h.dispatch(InkazuriteEvent.SetGlue(0.8f))
        h.dispatch(InkazuriteEvent.Reset)
        assertEquals(0.5f, h.state.spec.grindRatio, 1e-4f)
        assertEquals(0.5f, h.state.spec.glueRatio, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot maps counters and empty baseline all zero`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(-0.2f))
        h.dispatch(InkazuriteEvent.SetGrind(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(InkazuriteStats.Empty.snapshot().values.all { it == 0 })
        val merged = InkazuriteStats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    @Test
    fun `non finite glue is invalid and leaves state unchanged`() {
        val h = fresh()
        val before = h.state.saturation
        h.dispatch(InkazuriteEvent.SetGlue(Float.NaN))
        assertEquals(AzuriteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.saturation, 1e-4f)
    }

    @Test
    fun `merge two non empty stats sums each counter`() {
        val g = fresh()
        g.dispatch(InkazuriteEvent.SetGrind(-0.2f))
        val k = fresh()
        k.dispatch(InkazuriteEvent.SetGlue(0.3f))
        k.dispatch(InkazuriteEvent.SetGlue(0.3f))
        val merged = g.stats.merge(k.stats)
        assertEquals(3, merged.eventTotal)
        assertEquals(1, merged.clampedCount)
        assertEquals(1, merged.idempotentCount)
    }

    @Test
    fun `reset after invalid returns reset stage and plain mark`() {
        val h = fresh()
        h.dispatch(InkazuriteEvent.SetGrind(Float.POSITIVE_INFINITY))
        h.dispatch(InkazuriteEvent.Reset)
        assertEquals(AzuriteStage.Reset, h.stage)
        assertEquals(AzuriteMark.PLAIN, h.lastMark)
    }
}
