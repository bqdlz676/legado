package io.legado.app.core.host.shelfplinth2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 勒脚状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class Shelfplinth2HostTest {

    private fun fresh(seed: PlinthSpec = PlinthSpec(baseHeight = 0.5f, stepCount = 4)) =
        Shelfplinth2Host(seed)

    @Test
    fun `fresh host starts loose with seed footing`() {
        val h = fresh()
        assertEquals(PlinthStage.Loose, h.stage)
        assertEquals(0.5f, h.state.spec.baseHeight, 1e-6f)
        assertEquals(4, h.state.spec.stepCount)
        // 判据③初值：0.5×0.85 + 4×0.02 = 0.505
        assertEquals(0.505f, h.state.footing, 1e-6f)
        assertEquals(4, h.state.steps)
    }

    @Test
    fun `base outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Shelfplinth2Event.SetBase(-0.2f))
        assertEquals(0f, h.state.spec.baseHeight, 1e-6f)
        h.dispatch(Shelfplinth2Event.SetBase(1.3f))
        assertEquals(1f, h.state.spec.baseHeight, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(PlinthMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `steps outside one four are clamped`() {
        val h = fresh()
        h.dispatch(Shelfplinth2Event.SetSteps(0))
        assertEquals(1, h.state.spec.stepCount)
        h.dispatch(Shelfplinth2Event.SetSteps(5))
        assertEquals(4, h.state.spec.stepCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(PlinthMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `footing follows base weight eighty five and step weight two`() {
        val h = fresh(PlinthSpec(baseHeight = 1f, stepCount = 4))
        // 判据③：min(1, 1×0.85 + 4×0.02) = 0.93
        assertEquals(0.93f, h.state.footing, 1e-6f)
    }

    @Test
    fun `set crosses gate into set`() {
        val h = fresh(PlinthSpec(baseHeight = 1f, stepCount = 4))
        // 0.93 > 0.7
        h.dispatch(Shelfplinth2Event.Set)
        assertEquals(PlinthStage.Set, h.stage)
        assertEquals(PlinthMark.SET, h.lastMark)
        assertEquals(1, h.stats.setCount)
    }

    @Test
    fun `repeated identical base and steps are idempotent`() {
        val h = fresh()
        h.dispatch(Shelfplinth2Event.SetBase(0.5f))
        h.dispatch(Shelfplinth2Event.SetSteps(4))
        h.dispatch(Shelfplinth2Event.SetBase(0.5f))
        h.dispatch(Shelfplinth2Event.SetSteps(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(PlinthMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages loose bedded set reset are reachable`() {
        val h = fresh(PlinthSpec(baseHeight = 1f, stepCount = 4))
        assertEquals(PlinthStage.Loose, h.stage)
        h.dispatch(Shelfplinth2Event.SetBase(1f))
        assertEquals(PlinthStage.Bedded, h.stage)
        h.dispatch(Shelfplinth2Event.Set)
        assertEquals(PlinthStage.Set, h.stage)
        h.dispatch(Shelfplinth2Event.Reset)
        assertEquals(PlinthStage.Reset, h.stage)
    }

    @Test
    fun `lower edge base zero steps one yields minimal footing`() {
        val h = fresh(PlinthSpec(baseHeight = 0f, stepCount = 1))
        // 判据③下界：0×0.85 + 1×0.02 = 0.02
        assertEquals(0.02f, h.state.footing, 1e-6f)
        assertEquals(1, h.state.steps)
    }

    @Test
    fun `upper edge base one steps four stays within band`() {
        val h = fresh(PlinthSpec(baseHeight = 1f, stepCount = 4))
        assertEquals(1f, h.state.spec.baseHeight, 1e-6f)
        assertEquals(4, h.state.spec.stepCount)
        assertTrue(h.state.footing <= 1f)
    }

    @Test
    fun `non finite base enters invalid`() {
        val h = fresh()
        h.dispatch(Shelfplinth2Event.SetBase(Float.NaN))
        assertEquals(PlinthMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.spec.baseHeight.isNaN())
    }

    @Test
    fun `footing exactly gate stays bedded`() {
        // 严格不等号边界：0.8×0.85 + 1×0.02 = 0.7，等于闸门不入 Set。
        val h = fresh(PlinthSpec(baseHeight = 0.8f, stepCount = 1))
        h.dispatch(Shelfplinth2Event.Set)
        assertEquals(0.7f, h.state.footing, 1e-6f)
        assertEquals(PlinthStage.Bedded, h.stage)
        assertEquals(0, h.stats.setCount)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Shelfplinth2Event.SetBase(0.8f))
        h.dispatch(Shelfplinth2Event.Set)
        h.dispatch(Shelfplinth2Event.Reset)
        assertEquals(PlinthStage.Reset, h.stage)
        assertEquals(0.5f, h.state.spec.baseHeight, 1e-6f)
        assertEquals(4, h.state.spec.stepCount)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Shelfplinth2Event.SetBase(1.3f))
        h.dispatch(Shelfplinth2Event.Set)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Shelfplinth2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Shelfplinth2Stats.Empty.bump("successCount")
        val c = Shelfplinth2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Shelfplinth2Stats.Empty.merge(a))
        assertTrue(Shelfplinth2Stats.Empty.snapshot().values.all { it == 0 })
    }
}
