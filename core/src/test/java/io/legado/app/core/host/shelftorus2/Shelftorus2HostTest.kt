package io.legado.app.core.host.shelftorus2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆环线脚第二版状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 判据编号与 Model KDoc / Host 迁移要点一一对应；本包与无后缀 torus 包符号互不引用。
 */
class Shelftorus2HostTest {

    private fun host(beads: Int = 4, factor: Float = 0.5f): Shelftorus2Host =
        Shelftorus2Host(Torus2Spec(bulgeFactor = factor, beadCount = beads))

    @Test
    fun `judge6 fresh host starts flat with baseline spec`() {
        val h = host()
        assertEquals(Torus2Stage.Flat, h.stage)
        assertEquals(0.5f, h.state.spec.bulgeFactor, 1e-6f)
        assertEquals(4, h.state.spec.beadCount)
        assertEquals(4, h.state.lastBead)
    }

    @Test
    fun `judge1 factor below zero clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(Torus2Event.SetBulge(-0.3f))
        assertEquals(0f, h.state.spec.bulgeFactor, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Torus2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge1 factor above one clamps to one`() {
        val h = host()
        h.dispatch(Torus2Event.SetBulge(1.9f))
        assertEquals(1f, h.state.spec.bulgeFactor, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge1 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(Torus2Event.SetBulge(0f))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(Torus2Mark.PLAIN, h.lastMark)
        h.dispatch(Torus2Event.SetBulge(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge2 beads below one clamp to one`() {
        val h = host()
        h.dispatch(Torus2Event.SetBeads(0))
        assertEquals(1, h.state.spec.beadCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Torus2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge2 beads above twelve clamp to twelve`() {
        val h = host()
        h.dispatch(Torus2Event.SetBeads(20))
        assertEquals(12, h.state.spec.beadCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge2 inclusive bounds one and twelve are not clamped`() {
        val h = host(beads = 1)
        h.dispatch(Torus2Event.SetBeads(1))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(Torus2Event.SetBeads(12))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge3 bulge follows factor weight and bead unit`() {
        val h = host(beads = 4)
        h.dispatch(Torus2Event.SetBulge(0.8f))
        // 0.8×0.7 + 4×0.025 = 0.56 + 0.10 = 0.66
        assertEquals(0.66f, h.state.bulge, 1e-6f)
    }

    @Test
    fun `judge3 bulge is capped at one`() {
        val h = host(beads = 12)
        h.dispatch(Torus2Event.SetBulge(1f))
        // 1×0.7 + 12×0.025 = 0.70 + 0.30 = 1.00
        assertEquals(1f, h.state.bulge, 1e-6f)
    }

    @Test
    fun `judge4 odd beads with bulge above gate mark beaded`() {
        val h = host(beads = 3)
        h.dispatch(Torus2Event.SetBulge(1f))
        // 1×0.7 + 3×0.025 = 0.775，奇数珠串。
        assertTrue(h.state.spec.beadCount % 2 == 1)
        assertEquals(Torus2Stage.Beaded, h.stage)
        assertEquals(Torus2Mark.BEADED, h.lastMark)
        assertEquals(1, h.stats.beadedCount)
    }

    @Test
    fun `re-issuing bulge after beaded does not double count`() {
        val h = host(beads = 3)
        h.dispatch(Torus2Event.SetBulge(1f))
        assertEquals(1, h.stats.beadedCount)
        // 同态再发系数：成珠仍成立，边沿不翻转，计数不再增加。
        h.dispatch(Torus2Event.SetBulge(0.9f))
        assertEquals(Torus2Stage.Beaded, h.stage)
        assertEquals(1, h.stats.beadedCount)
    }

    @Test
    fun `judge4 even beads do not read beaded`() {
        val h = host(beads = 4)
        h.dispatch(Torus2Event.SetBulge(1f))
        assertFalse(h.state.spec.beadCount % 2 == 1)
        assertEquals(Torus2Stage.Bulged, h.stage)
    }

    @Test
    fun `judge4 bulge exactly gate with odd beads is not beaded`() {
        val h = host(beads = 3)
        h.dispatch(Torus2Event.SetBulge(0.75f))
        // 0.75×0.7 + 3×0.025 = 0.525 + 0.075 = 0.600，严格大于才成珠。
        assertEquals(0.6f, h.state.bulge, 1e-6f)
        assertFalse(h.state.spec.beadCount % 2 == 1 && h.state.bulge > 0.6f)
        assertEquals(Torus2Stage.Bulged, h.stage)
    }

    @Test
    fun `judge5 repeating same spec and stage is idempotent and bulge unchanged`() {
        val h = host(beads = 4)
        h.dispatch(Torus2Event.SetBulge(0.8f))
        val bulgeAfterFirst = h.state.bulge
        h.dispatch(Torus2Event.SetBulge(0.8f))
        assertEquals(bulgeAfterFirst, h.state.bulge, 1e-6f)
        assertEquals(Torus2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `judge6 reset lands reset and a new set leaves reset`() {
        val h = host()
        h.dispatch(Torus2Event.SetBulge(0.8f))
        h.dispatch(Torus2Event.Reset)
        assertEquals(Torus2Stage.Reset, h.stage)
        h.dispatch(Torus2Event.SetBulge(0.3f))
        assertEquals(Torus2Stage.Bulged, h.stage)
    }

    @Test
    fun `boundary non finite factor is rejected and state untouched`() {
        val h = host()
        h.dispatch(Torus2Event.SetBulge(Float.NaN))
        assertEquals(Torus2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Torus2Stage.Flat, h.stage)
        h.dispatch(Torus2Event.SetBulge(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `last bead readback tracks clamped bead count`() {
        val h = host()
        h.dispatch(Torus2Event.SetBeads(9))
        assertEquals(9, h.state.lastBead)
        h.dispatch(Torus2Event.SetBeads(30))
        assertEquals(12, h.state.lastBead)
    }

    @Test
    fun `stats snapshot exposes counters and merge adds fields associatively`() {
        val h = host()
        h.dispatch(Torus2Event.SetBulge(0.8f))
        h.dispatch(Torus2Event.SetBeads(5))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val merged = Shelftorus2Stats.Empty.merge(h.stats).merge(h.stats)
        assertEquals(h.stats.eventTotal * 2, merged.eventTotal)
        assertEquals(h.stats.successCount * 2, merged.successCount)
        assertTrue(Shelftorus2Stats.Empty.snapshot().values.all { it == 0 })
    }
}
