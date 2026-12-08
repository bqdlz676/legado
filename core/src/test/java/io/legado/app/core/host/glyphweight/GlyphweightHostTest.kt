package io.legado.app.core.host.glyphweight

import io.legado.app.core.host.glyphweight.GlyphweightEvent
import io.legado.app.core.host.glyphweight.GlyphweightHost
import io.legado.app.core.host.glyphweight.GlyphweightStage
import io.legado.app.core.host.glyphweight.WeightGrade
import io.legado.app.core.host.glyphweight.WeightQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字重换算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GlyphweightHostTest {

    private fun apply(host: GlyphweightHost, grade: WeightGrade, stroke: Int, tracking: Int) {
        host.dispatch(GlyphweightEvent.Apply(WeightQuery(grade, stroke, tracking, 0L)))
    }

    @Test
    fun `regular grade leaves base values unchanged`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Regular, 10, 2)
        assertEquals(10, h.state.result?.stroke)
        assertEquals(2, h.state.result?.tracking)
        assertEquals(GlyphweightStage.Ready, h.stage)
        assertFalse(h.state.result?.clamped ?: true)
    }

    @Test
    fun `thin grade applies minus stroke plus tracking`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Thin, 10, 2)
        assertEquals(8, h.state.result?.stroke)
        assertEquals(3, h.state.result?.tracking)
    }

    @Test
    fun `bold grade applies plus stroke minus tracking`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Bold, 10, 2)
        assertEquals(13, h.state.result?.stroke)
        assertEquals(1, h.state.result?.tracking)
    }

    @Test
    fun `stroke clamps to lower bound when underflow`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Thin, 0, 2)
        assertEquals(0, h.state.result?.stroke)
        assertTrue(h.state.result?.clamped ?: false)
        assertEquals(GlyphweightStage.Degraded, h.stage)
    }

    @Test
    fun `stroke clamps to upper bound when overflow`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Bold, 32, 2)
        assertEquals(32, h.state.result?.stroke)
        assertTrue(h.state.result?.clamped ?: false)
    }

    @Test
    fun `tracking clamps to upper bound when overflow`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Thin, 10, 16)
        assertEquals(16, h.state.result?.tracking)
        assertTrue(h.state.result?.clamped ?: false)
    }

    @Test
    fun `negative base stroke enters failed`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Regular, -1, 2)
        assertEquals(GlyphweightStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative base tracking enters failed`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Regular, 10, -3)
        assertEquals(GlyphweightStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `clamp count records both clamped elements`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Thin, 0, 16)
        assertEquals(2, h.stats.clampCount)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Bold, 10, 2)
        h.dispatch(GlyphweightEvent.Reset)
        assertEquals(GlyphweightStage.Empty, h.stage)
        assertEquals(null, h.state.result)
    }

    @Test
    fun `profile table carries fixed compensation`() {
        assertEquals(-2, GlyphweightHost.profile(WeightGrade.Thin).strokeComp)
        assertEquals(1, GlyphweightHost.profile(WeightGrade.Thin).trackingAdd)
        assertEquals(3, GlyphweightHost.profile(WeightGrade.Bold).strokeComp)
        assertEquals(-1, GlyphweightHost.profile(WeightGrade.Bold).trackingAdd)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Regular, 10, 2)
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["applyCount"])
        assertEquals(0, snap["clampCount"])
    }

    @Test
    fun `second apply overwrites prior result`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Thin, 10, 2)
        apply(h, WeightGrade.Bold, 20, 4)
        assertEquals(23, h.state.result?.stroke)
        assertEquals(3, h.state.result?.tracking)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `基准零值不判失败且不钳位`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Regular, 0, 0)
        assertEquals(GlyphweightStage.Ready, h.stage)
        assertEquals(0, h.state.result?.stroke)
        assertEquals(0, h.state.result?.tracking)
        assertFalse(h.state.result?.clamped ?: true)
    }

    @Test
    fun `综合批次就绪降级失败分项计数回查`() {
        val h = GlyphweightHost()
        apply(h, WeightGrade.Regular, 10, 2)
        apply(h, WeightGrade.Thin, 0, 16)
        apply(h, WeightGrade.Regular, -1, 2)
        val s = h.stats
        assertEquals(3, s.eventTotal)
        assertEquals(2, s.applyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.failedCount)
        assertEquals(2, s.clampCount)
    }
}
