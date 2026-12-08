package io.legado.app.core.host.inkorpiment2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 雌黄墨状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入其他测试框架）。
 */
class Inkorpiment2HostTest {

    private fun fresh(seed: OrpimentSpec = OrpimentSpec(sulfurRatio = 0.5f, glueRatio = 0.4f)) =
        Inkorpiment2Host(seed)

    @Test
    fun `fresh host starts dull with seed luster`() {
        val h = fresh()
        assertEquals(OrpimentStage.Dull, h.stage)
        assertEquals(0.5f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(0.4f, h.state.spec.glueRatio, 1e-6f)
        // 判据③初值：0.5×0.65 + 0.4×0.25 = 0.425
        assertEquals(0.425f, h.state.luster, 1e-6f)
        assertFalse(h.state.toxic)
    }

    @Test
    fun `sulfur outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(-0.2f))
        assertEquals(0f, h.state.spec.sulfurRatio, 1e-6f)
        h.dispatch(Inkorpiment2Event.SetSulfur(1.3f))
        assertEquals(1f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(OrpimentMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `glue outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetGlue(-0.1f))
        assertEquals(0f, h.state.spec.glueRatio, 1e-6f)
        h.dispatch(Inkorpiment2Event.SetGlue(1.2f))
        assertEquals(1f, h.state.spec.glueRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(OrpimentMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `luster follows sulfur weight sixty five and glue weight twenty five`() {
        val h = fresh(OrpimentSpec(sulfurRatio = 1f, glueRatio = 1f))
        // 判据③：min(1, 1×0.65 + 1×0.25) = 0.9
        assertEquals(0.9f, h.state.luster, 1e-6f)
    }

    @Test
    fun `sulfur above seven turns toxic`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(0.8f))
        assertTrue(h.state.toxic)
        h.dispatch(Inkorpiment2Event.SetSulfur(0.7f))
        assertFalse(h.state.toxic)
    }

    @Test
    fun `repeated identical sulfur and glue are idempotent`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(0.5f))
        h.dispatch(Inkorpiment2Event.SetGlue(0.4f))
        h.dispatch(Inkorpiment2Event.SetSulfur(0.5f))
        h.dispatch(Inkorpiment2Event.SetGlue(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(OrpimentMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages dull polished lustrous reset are reachable`() {
        val h = fresh(OrpimentSpec(sulfurRatio = 1f, glueRatio = 1f))
        assertEquals(OrpimentStage.Dull, h.stage)
        h.dispatch(Inkorpiment2Event.SetSulfur(1f))
        assertEquals(OrpimentStage.Polished, h.stage)
        h.dispatch(Inkorpiment2Event.Polish)
        assertEquals(OrpimentStage.Lustrous, h.stage)
        h.dispatch(Inkorpiment2Event.Reset)
        assertEquals(OrpimentStage.Reset, h.stage)
    }

    @Test
    fun `lower edge zero zero yields minimal luster`() {
        val h = fresh(OrpimentSpec(sulfurRatio = 0f, glueRatio = 0f))
        // 判据③下界：0×0.65 + 0×0.25 = 0
        assertEquals(0f, h.state.luster, 1e-6f)
        assertFalse(h.state.toxic)
    }

    @Test
    fun `upper edge one one stays within band`() {
        val h = fresh(OrpimentSpec(sulfurRatio = 1f, glueRatio = 1f))
        assertEquals(1f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(1f, h.state.spec.glueRatio, 1e-6f)
        assertTrue(h.state.luster <= 1f)
    }

    @Test
    fun `non finite sulfur enters invalid`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(Float.NaN))
        assertEquals(OrpimentMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.spec.sulfurRatio.isNaN())
    }

    @Test
    fun `sulfur exactly seven stays non toxic`() {
        // 严格不等号边界：硫比 == 0.7 不落 toxic=true。
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(0.7f))
        assertFalse(h.state.toxic)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(0.9f))
        h.dispatch(Inkorpiment2Event.Polish)
        h.dispatch(Inkorpiment2Event.Reset)
        assertEquals(OrpimentStage.Reset, h.stage)
        assertEquals(0.5f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(0.4f, h.state.spec.glueRatio, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(1.3f))
        h.dispatch(Inkorpiment2Event.Polish)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Inkorpiment2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Inkorpiment2Stats.Empty.bump("successCount")
        val c = Inkorpiment2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Inkorpiment2Stats.Empty.merge(a))
        assertTrue(Inkorpiment2Stats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset after invalid restores seed and clears mark`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(Float.NaN))
        h.dispatch(Inkorpiment2Event.Reset)
        assertEquals(OrpimentStage.Reset, h.stage)
        assertEquals(0.5f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(0.4f, h.state.spec.glueRatio, 1e-6f)
        assertEquals(OrpimentMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `infinite sulfur in either direction enters invalid`() {
        val h = fresh()
        h.dispatch(Inkorpiment2Event.SetSulfur(Float.POSITIVE_INFINITY))
        assertEquals(OrpimentMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.spec.sulfurRatio.isInfinite())
        h.dispatch(Inkorpiment2Event.SetSulfur(Float.NEGATIVE_INFINITY))
        assertEquals(OrpimentMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidCount)
    }
}
