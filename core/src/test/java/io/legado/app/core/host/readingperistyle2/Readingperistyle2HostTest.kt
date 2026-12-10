package io.legado.app.core.host.readingperistyle2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 周柱廊状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入其他测试框架）。
 */
class Readingperistyle2HostTest {

    private fun fresh(seed: PeristyleSpec = PeristyleSpec(columnCount = 4, shadeLevel = 0.5f)) =
        Readingperistyle2Host(seed)

    @Test
    fun `fresh host starts open with seed shade`() {
        val h = fresh()
        assertEquals(PeristyleStage.Open, h.stage)
        assertEquals(4, h.state.spec.columnCount)
        assertEquals(0.5f, h.state.shade, 1e-6f)
        assertEquals(0, h.state.walkers)
    }

    @Test
    fun `column count out of band clamps at construction`() {
        val low = Readingperistyle2Host(PeristyleSpec(columnCount = 1, shadeLevel = 0.5f))
        assertEquals(2, low.state.spec.columnCount)
        val high = Readingperistyle2Host(PeristyleSpec(columnCount = 65, shadeLevel = 0.5f))
        assertEquals(64, high.state.spec.columnCount)
    }

    @Test
    fun `shade outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.SetShade(-0.2f))
        assertEquals(0f, h.state.shade, 1e-6f)
        h.dispatch(Readingperistyle2Event.SetShade(1.3f))
        assertEquals(1f, h.state.shade, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(PeristyleMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `walkers capped at column count`() {
        val h = fresh()
        repeat(4) { h.dispatch(Readingperistyle2Event.Enter) }
        assertEquals(4, h.state.walkers)
        // 满廊再入廊挡回，人数不越柱数上限。
        h.dispatch(Readingperistyle2Event.Enter)
        assertEquals(4, h.state.walkers)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `leaving empty colonnade keeps zero`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.Leave)
        assertEquals(0, h.state.walkers)
        assertEquals(PeristyleMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `walkers reach column count enters crowded`() {
        val h = fresh()
        repeat(3) { h.dispatch(Readingperistyle2Event.Enter) }
        assertEquals(PeristyleStage.Walking, h.stage)
        h.dispatch(Readingperistyle2Event.Enter)
        assertEquals(4, h.state.walkers)
        assertEquals(PeristyleStage.Crowded, h.stage)
        assertEquals(PeristyleMark.CROWDED, h.lastMark)
        assertEquals(1, h.stats.crowdedCount)
    }

    @Test
    fun `repeated identical shade is idempotent`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.SetShade(0.5f))
        h.dispatch(Readingperistyle2Event.SetShade(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(PeristyleMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `four stages open walking crowded closed are reachable`() {
        val h = fresh()
        assertEquals(PeristyleStage.Open, h.stage)
        h.dispatch(Readingperistyle2Event.Enter)
        assertEquals(PeristyleStage.Walking, h.stage)
        repeat(3) { h.dispatch(Readingperistyle2Event.Enter) }
        assertEquals(PeristyleStage.Crowded, h.stage)
        h.dispatch(Readingperistyle2Event.Reset)
        assertEquals(PeristyleStage.Closed, h.stage)
    }

    @Test
    fun `lower edge two columns zero shade`() {
        val h = fresh(PeristyleSpec(columnCount = 2, shadeLevel = 0f))
        assertEquals(2, h.state.spec.columnCount)
        assertEquals(0f, h.state.shade, 1e-6f)
    }

    @Test
    fun `upper edge sixty four columns one shade`() {
        val h = fresh(PeristyleSpec(columnCount = 64, shadeLevel = 1f))
        assertEquals(64, h.state.spec.columnCount)
        assertEquals(1f, h.state.shade, 1e-6f)
        assertTrue(h.state.walkers <= h.state.spec.columnCount)
    }

    @Test
    fun `non finite shade enters invalid`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.SetShade(Float.NaN))
        assertEquals(PeristyleMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.shade.isNaN())
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.Enter)
        h.dispatch(Readingperistyle2Event.SetShade(0.8f))
        h.dispatch(Readingperistyle2Event.Reset)
        assertEquals(PeristyleStage.Closed, h.stage)
        assertEquals(0, h.state.walkers)
        assertEquals(0.5f, h.state.shade, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.SetShade(1.3f))
        h.dispatch(Readingperistyle2Event.Enter)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Readingperistyle2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Readingperistyle2Stats.Empty.bump("successCount")
        val c = Readingperistyle2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Readingperistyle2Stats.Empty.merge(a))
        assertTrue(Readingperistyle2Stats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：入廊 + 设遮荫两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.Enter)
        h.dispatch(Readingperistyle2Event.SetShade(0.8f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：入廊 1 人后出廊，人数落地 0，状态由 Walking 回落 Open。
    @Test
    fun `leaving last walker returns colonnade to open`() {
        val h = fresh()
        h.dispatch(Readingperistyle2Event.Enter)
        assertEquals(PeristyleStage.Walking, h.stage)
        h.dispatch(Readingperistyle2Event.Leave)
        assertEquals(0, h.state.walkers)
        assertEquals(PeristyleStage.Open, h.stage)
    }
}
