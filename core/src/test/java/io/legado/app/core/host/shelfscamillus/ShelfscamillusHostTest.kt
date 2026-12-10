package io.legado.app.core.host.shelfscamillus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱础凹线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfscamillusHostTest {

    @Test
    fun `fresh host starts empty with zero steadiness and no eccentric`() {
        val h = ShelfscamillusHost()
        assertEquals(ShelfscamillusStage.Empty, h.stage)
        assertEquals(0f, h.state.steadiness, 1e-4f)
        assertFalse(h.state.eccentric)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        assertEquals(ShelfscamillusStage.Ready, h.stage)
        assertEquals(22.5f, h.state.spec.channelWidthMm, 1e-4f)
    }

    @Test
    fun `standard width and setback compute half steadiness without eccentric`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(15f))
        // 22.5/45×0.5 + (30−15)/30×0.5 = 0.25 + 0.25 = 0.5；15 > 22 不成立，不偏心。
        assertEquals(0.5f, h.state.steadiness, 1e-4f)
        assertFalse(h.state.eccentric)
        assertEquals(ShelfscamillusStage.Ready, h.stage)
    }

    @Test
    fun `width below one clamps to one and above forty five clamps to forty five`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(0f))
        assertEquals(1f, h.state.spec.channelWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfscamillusEvent.SetWidth(90f))
        assertEquals(45f, h.state.spec.channelWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setback below zero clamps to zero and above thirty clamps to thirty`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(-5f))
        assertEquals(0f, h.state.spec.setBackMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfscamillusEvent.SetSetback(60f))
        assertEquals(30f, h.state.spec.setBackMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `deep setback marks eccentric and degrades`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(26f))
        // 26 > 22，判偏心档。
        assertTrue(h.state.eccentric)
        assertEquals(1, h.stats.eccentricCount)
        assertEquals(ShelfscamillusMark.ECCENTRIC, h.lastMark)
        assertEquals(ShelfscamillusStage.Degraded, h.stage)
    }

    @Test
    fun `setback exactly twenty two does not eccentric`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(22f))
        // 严格大于 22 才偏心，22 临界值不偏心。
        assertFalse(h.state.eccentric)
    }

    @Test
    fun `width event reads back eccentric without double counting`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(26f))
        h.dispatch(ShelfscamillusEvent.SetWidth(24f))
        assertTrue(h.state.eccentric)
        assertEquals(1, h.stats.eccentricCount)
        assertEquals(ShelfscamillusMark.PLAIN, h.lastMark)
    }

    @Test
    fun `steadiness never exceeds one even at full width and zero setback`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(45f))
        h.dispatch(ShelfscamillusEvent.SetSetback(0f))
        assertTrue(h.state.steadiness <= 1f)
        assertEquals(1f, h.state.steadiness, 1e-4f)
    }

    @Test
    fun `repeating same width and setback is idempotent`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(15f))
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(15f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfscamillusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.steadiness, 1e-4f)
    }

    @Test
    fun `setback before width is rejected and stays empty`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetSetback(15f))
        assertEquals(ShelfscamillusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfscamillusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `width event before setback is known does not set eccentric flag`() {
        // 未设回落展距前，宽事件不触发偏心回读（setbackKnown 闸门），空数据不误报偏心位。
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetWidth(24f))
        assertFalse(h.state.eccentric)
        assertEquals(0, h.stats.eccentricCount)
    }

    @Test
    fun `raising setback out of gate clears eccentric flag but keeps degraded sticky`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(26f))
        h.dispatch(ShelfscamillusEvent.SetSetback(10f))
        assertFalse(h.state.eccentric)
        assertEquals(ShelfscamillusStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(15f))
        h.dispatch(ShelfscamillusEvent.Reset)
        assertEquals(ShelfscamillusStage.Empty, h.stage)
        assertEquals(0f, h.state.steadiness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(0f))
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        assertEquals(ShelfscamillusStage.Degraded, h.stage)
        assertEquals(22.5f, h.state.spec.channelWidthMm, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(15f))
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfscamillusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `nan width drives host failed and later events rejected`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(Float.NaN))
        assertEquals(ShelfscamillusStage.Failed, h.stage)
        assertEquals(ShelfscamillusMark.INVALID, h.lastMark)
        h.dispatch(ShelfscamillusEvent.SetSetback(10f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `nan setback drives host failed and reset recovers empty`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(Float.POSITIVE_INFINITY))
        assertEquals(ShelfscamillusStage.Failed, h.stage)
        h.dispatch(ShelfscamillusEvent.Reset)
        assertEquals(ShelfscamillusStage.Empty, h.stage)
        assertFalse(h.state.eccentric)
    }

    // 主路径：凹线宽等于下限 1mm 不钳制，回读宽度，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(1f))
        assertEquals(1f, h.state.spec.channelWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：回落深度等于上限 30mm 不钳制，回读深度，不计 clamped（偏心标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `setback equal upper bound clamps neither`() {
        val h = ShelfscamillusHost()
        h.dispatch(ShelfscamillusEvent.SetWidth(22.5f))
        h.dispatch(ShelfscamillusEvent.SetSetback(30f))
        assertEquals(30f, h.state.spec.setBackMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
