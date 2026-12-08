package io.legado.app.core.host.inkboneblack2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 骨黑墨状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class Inkboneblack2HostTest {

    private fun fresh(seed: BoneblackSpec = BoneblackSpec(charRatio = 0.5f, glueRatio = 0.4f)) =
        Inkboneblack2Host(seed)

    @Test
    fun `fresh host starts raw with seed depth`() {
        val h = fresh()
        assertEquals(BoneblackStage.Raw, h.stage)
        assertEquals(0.5f, h.state.spec.charRatio, 1e-6f)
        assertEquals(0.4f, h.state.spec.glueRatio, 1e-6f)
        // 判据③初值：0.5×0.8 + 0.4×0.15 = 0.46
        assertEquals(0.46f, h.state.depth, 1e-6f)
        assertFalse(h.state.cooled)
    }

    @Test
    fun `char outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetChar(-0.2f))
        assertEquals(0f, h.state.spec.charRatio, 1e-6f)
        h.dispatch(Inkboneblack2Event.SetChar(1.3f))
        assertEquals(1f, h.state.spec.charRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(BoneblackMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `glue outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueRatio, 1e-6f)
        h.dispatch(Inkboneblack2Event.SetGlue(1.3f))
        assertEquals(1f, h.state.spec.glueRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(BoneblackMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `depth follows char weight eighty and glue weight fifteen`() {
        val h = fresh(BoneblackSpec(charRatio = 1f, glueRatio = 1f))
        // 判据③：min(1, 1×0.8 + 1×0.15) = 0.95
        assertEquals(0.95f, h.state.depth, 1e-6f)
    }

    @Test
    fun `cooled turns true only after cool when char above gate`() {
        val h = fresh(BoneblackSpec(charRatio = 0.8f, glueRatio = 0.4f))
        // 判据④：炭料比 > 0.6，Cool 之前 cooled 必须为 false。
        assertFalse(h.state.cooled)
        h.dispatch(Inkboneblack2Event.Cool)
        assertTrue(h.state.cooled)
    }

    @Test
    fun `repeated identical char and glue are idempotent`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetChar(0.5f))
        h.dispatch(Inkboneblack2Event.SetGlue(0.4f))
        h.dispatch(Inkboneblack2Event.SetChar(0.5f))
        h.dispatch(Inkboneblack2Event.SetGlue(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(BoneblackMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages raw burnt deep reset are reachable`() {
        val h = fresh(BoneblackSpec(charRatio = 1f, glueRatio = 1f))
        assertEquals(BoneblackStage.Raw, h.stage)
        h.dispatch(Inkboneblack2Event.SetChar(1f))
        assertEquals(BoneblackStage.Burnt, h.stage)
        h.dispatch(Inkboneblack2Event.Cool)
        assertEquals(BoneblackStage.Deep, h.stage)
        h.dispatch(Inkboneblack2Event.Reset)
        assertEquals(BoneblackStage.Reset, h.stage)
    }

    @Test
    fun `lower edge char zero glue zero yields zero depth`() {
        val h = fresh(BoneblackSpec(charRatio = 0f, glueRatio = 0f))
        assertEquals(0f, h.state.depth, 1e-6f)
        assertFalse(h.state.cooled)
    }

    @Test
    fun `upper edge char one glue one stays within band`() {
        val h = fresh(BoneblackSpec(charRatio = 1f, glueRatio = 1f))
        assertEquals(1f, h.state.spec.charRatio, 1e-6f)
        assertEquals(1f, h.state.spec.glueRatio, 1e-6f)
        assertTrue(h.state.depth <= 1f)
    }

    @Test
    fun `non finite char enters invalid`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetChar(Float.NaN))
        assertEquals(BoneblackMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.spec.charRatio.isNaN())
    }

    @Test
    fun `depth exactly gate stays burnt`() {
        // 严格不等号边界：0.875×0.8 + 0×0.15 = 0.7，等于闸门不入 Deep。
        val h = fresh(BoneblackSpec(charRatio = 0.875f, glueRatio = 0f))
        h.dispatch(Inkboneblack2Event.Cool)
        assertEquals(0.7f, h.state.depth, 1e-6f)
        assertEquals(BoneblackStage.Burnt, h.stage)
        assertEquals(0, h.stats.deepCount)
    }

    @Test
    fun `cool keeps cooled false when char at or below gate`() {
        // 判据④边界：炭料比 ≤ 0.6，退火后 cooled 仍为 false。
        val h = fresh(BoneblackSpec(charRatio = 0.5f, glueRatio = 0.4f))
        h.dispatch(Inkboneblack2Event.Cool)
        assertFalse(h.state.cooled)
        assertEquals(BoneblackStage.Burnt, h.stage)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetChar(0.8f))
        h.dispatch(Inkboneblack2Event.Cool)
        h.dispatch(Inkboneblack2Event.Reset)
        assertEquals(BoneblackStage.Reset, h.stage)
        assertEquals(0.5f, h.state.spec.charRatio, 1e-6f)
        assertEquals(0.4f, h.state.spec.glueRatio, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetChar(1.3f))
        h.dispatch(Inkboneblack2Event.Cool)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Inkboneblack2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Inkboneblack2Stats.Empty.bump("successCount")
        val c = Inkboneblack2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Inkboneblack2Stats.Empty.merge(a))
        assertTrue(Inkboneblack2Stats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `infinite glue enters invalid and leaves glue unchanged`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals(BoneblackMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0.4f, h.state.spec.glueRatio, 1e-6f)
    }

    @Test
    fun `reset after invalid restores seed and cooled false`() {
        val h = fresh()
        h.dispatch(Inkboneblack2Event.SetChar(Float.NaN))
        h.dispatch(Inkboneblack2Event.Reset)
        assertEquals(BoneblackStage.Reset, h.stage)
        assertEquals(0.5f, h.state.spec.charRatio, 1e-6f)
        assertFalse(h.state.cooled)
    }

    @Test
    fun `bump unknown key leaves stats unchanged`() {
        val empty = Inkboneblack2Stats.Empty
        assertEquals(empty, empty.bump("unknownKey"))
    }
}
