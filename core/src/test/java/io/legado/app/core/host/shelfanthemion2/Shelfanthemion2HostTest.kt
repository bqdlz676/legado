package io.legado.app.core.host.shelfanthemion2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 棕叶饰状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入其他测试框架）。
 */
class Shelfanthemion2HostTest {

    private fun fresh(seed: AnthemionSpec = AnthemionSpec(leafSpan = 0.5f, petalCount = 4)) =
        Shelfanthemion2Host(seed)

    @Test
    fun `fresh host starts bud with seed bloom`() {
        val h = fresh()
        assertEquals(AnthemionStage.Bud, h.stage)
        assertEquals(0.5f, h.state.spec.leafSpan, 1e-6f)
        assertEquals(4, h.state.spec.petalCount)
        // 判据③初值：0.5×0.8 + 4×0.015 = 0.46
        assertEquals(0.46f, h.state.bloom, 1e-6f)
        assertEquals(4, h.state.petals)
    }

    @Test
    fun `span outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Shelfanthemion2Event.SetSpan(-0.2f))
        assertEquals(0f, h.state.spec.leafSpan, 1e-6f)
        h.dispatch(Shelfanthemion2Event.SetSpan(1.3f))
        assertEquals(1f, h.state.spec.leafSpan, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(AnthemionMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `petals outside one sixteen are clamped`() {
        val h = fresh()
        h.dispatch(Shelfanthemion2Event.SetPetals(0))
        assertEquals(1, h.state.spec.petalCount)
        h.dispatch(Shelfanthemion2Event.SetPetals(17))
        assertEquals(16, h.state.spec.petalCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(AnthemionMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `bloom follows span weight eighty and petal weight fifteen`() {
        val h = fresh(AnthemionSpec(leafSpan = 1f, petalCount = 16))
        // 判据③：min(1, 1×0.8 + 16×0.015) = min(1, 1.04) = 1
        assertEquals(1f, h.state.bloom, 1e-6f)
    }

    @Test
    fun `unfold crosses gate into bloomed`() {
        val h = fresh(AnthemionSpec(leafSpan = 1f, petalCount = 12))
        // 0.8 + 12×0.015 = 0.98 > 0.75
        h.dispatch(Shelfanthemion2Event.Unfold)
        assertEquals(AnthemionStage.Bloomed, h.stage)
        assertEquals(AnthemionMark.BLOOMED, h.lastMark)
        assertEquals(1, h.stats.bloomedCount)
    }

    @Test
    fun `repeated identical span and petals are idempotent`() {
        val h = fresh()
        h.dispatch(Shelfanthemion2Event.SetSpan(0.5f))
        h.dispatch(Shelfanthemion2Event.SetPetals(4))
        h.dispatch(Shelfanthemion2Event.SetSpan(0.5f))
        h.dispatch(Shelfanthemion2Event.SetPetals(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(AnthemionMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages bud unfolding bloomed reset are reachable`() {
        val h = fresh(AnthemionSpec(leafSpan = 1f, petalCount = 12))
        assertEquals(AnthemionStage.Bud, h.stage)
        h.dispatch(Shelfanthemion2Event.SetSpan(1f))
        assertEquals(AnthemionStage.Unfolding, h.stage)
        h.dispatch(Shelfanthemion2Event.Unfold)
        assertEquals(AnthemionStage.Bloomed, h.stage)
        h.dispatch(Shelfanthemion2Event.Reset)
        assertEquals(AnthemionStage.Reset, h.stage)
    }

    @Test
    fun `lower edge span zero petals one yields minimal bloom`() {
        val h = fresh(AnthemionSpec(leafSpan = 0f, petalCount = 1))
        // 判据③下界：0×0.8 + 1×0.015 = 0.015
        assertEquals(0.015f, h.state.bloom, 1e-6f)
        assertEquals(1, h.state.petals)
    }

    @Test
    fun `upper edge span one petals sixteen stays within band`() {
        val h = fresh(AnthemionSpec(leafSpan = 1f, petalCount = 16))
        assertEquals(1f, h.state.spec.leafSpan, 1e-6f)
        assertEquals(16, h.state.spec.petalCount)
        assertTrue(h.state.bloom <= 1f)
    }

    @Test
    fun `non finite span enters invalid`() {
        val h = fresh()
        h.dispatch(Shelfanthemion2Event.SetSpan(Float.NaN))
        assertEquals(AnthemionMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.spec.leafSpan.isNaN())
    }

    @Test
    fun `bloom exactly gate stays unfolding`() {
        // 严格不等号边界：0.75×0.8 + 10×0.015 = 0.75，等于闸门不入 Bloomed。
        val h = fresh(AnthemionSpec(leafSpan = 0.75f, petalCount = 10))
        h.dispatch(Shelfanthemion2Event.Unfold)
        assertEquals(0.75f, h.state.bloom, 1e-6f)
        assertEquals(AnthemionStage.Unfolding, h.stage)
        assertEquals(0, h.stats.bloomedCount)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Shelfanthemion2Event.SetSpan(0.8f))
        h.dispatch(Shelfanthemion2Event.Unfold)
        h.dispatch(Shelfanthemion2Event.Reset)
        assertEquals(AnthemionStage.Reset, h.stage)
        assertEquals(0.5f, h.state.spec.leafSpan, 1e-6f)
        assertEquals(4, h.state.spec.petalCount)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Shelfanthemion2Event.SetSpan(1.3f))
        h.dispatch(Shelfanthemion2Event.Unfold)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Shelfanthemion2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Shelfanthemion2Stats.Empty.bump("successCount")
        val c = Shelfanthemion2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Shelfanthemion2Stats.Empty.merge(a))
        assertTrue(Shelfanthemion2Stats.Empty.snapshot().values.all { it == 0 })
    }
}
