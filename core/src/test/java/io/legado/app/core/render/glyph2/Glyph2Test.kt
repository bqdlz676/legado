package io.legado.app.core.render.glyph2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字形度量 / 字距缓存单测。
 * 三线齐备：正常（字段透传、命中回填）、边界（缺字段比例兜底、空请求命中率）、
 * 非法（字号 0 / 负、字号非正字距键）。单测只写不跑，留云端 CI 执行。
 */
class Glyph2Test {

    // —— 度量 Metric2 ——

    /** 正常：全部字段给定，原样透传，不走兜底。 */
    @Test
    fun `measure keeps provided fields`() {
        val m = Metric2.measure(
            sizePx = 16.0, width = 9.0, height = 16.0,
            baseline = 12.0, ascent = 12.0, descent = 4.0,
        )
        assertFalse(m.invalid)
        assertFalse(m.fellBack)
        assertEquals(9.0, m.advanceWidth, 1e-9)
        assertEquals(12.0, m.baseline, 1e-9)
        assertEquals(4.0, m.descent, 1e-9)
    }

    /** 边界：缺字段按标称字号比例兜底，fellBack 置真。 */
    @Test
    fun `measure falls back to size fractions`() {
        val m = Metric2.measure(sizePx = 20.0)
        assertTrue(m.fellBack)
        assertFalse(m.invalid)
        assertEquals(20.0 * Metric2.WIDTH_FRACTION, m.advanceWidth, 1e-9)
        assertEquals(20.0, m.height, 1e-9)
        assertEquals(20.0 * Metric2.BASELINE_FRACTION, m.baseline, 1e-9)
        assertEquals(20.0 * Metric2.ASCENT_FRACTION, m.ascent, 1e-9)
        assertEquals(20.0 * Metric2.DESCENT_FRACTION, m.descent, 1e-9)
    }

    /** 非法：字号为 0，全字段归零并标 invalid，不返 null。 */
    @Test
    fun `measure zero size is invalid`() {
        val m = Metric2.measure(sizePx = 0.0, width = 8.0)
        assertTrue(m.invalid)
        assertEquals(0.0, m.advanceWidth, 1e-9)
        assertEquals(0.0, m.height, 1e-9)
        assertEquals(0.0, m.baseline, 1e-9)
    }

    /** 非法：字号为负，同样走 invalid 支路。 */
    @Test
    fun `measure negative size is invalid`() {
        val m = Metric2.measure(sizePx = -4.0)
        assertTrue(m.invalid)
        assertTrue(m.advanceWidth == 0.0)
    }

    /** 边界：累加器记录一次兜底度量，回退占比正确。 */
    @Test
    fun `recorder counts fallback measure`() {
        val recorder = GlyphStats2Recorder()
        recorder.recordMeasure(fellBack = true)
        recorder.recordMeasure(fellBack = false)
        val s = recorder.snapshot()
        assertEquals(2L, s.measures)
        assertEquals(1L, s.fallbacks)
        assertEquals(0.5, s.fallbackRatio, 1e-9)
    }

    // —— 字距 Kern2 ——

    /** 未命中：返 0 并记一次 miss。 */
    @Test
    fun `kern miss returns zero and records miss`() {
        val recorder = GlyphStats2Recorder()
        val kern = Kern2(recorder)
        assertEquals(0.0, kern.kerning(16, 'a', 'b'), 1e-9)
        val s = recorder.snapshot()
        assertEquals(0L, s.kernHits)
        assertEquals(1L, s.kernMisses)
    }

    /** 正常：回填后命中，返回缓存字距。 */
    @Test
    fun `kern hit returns cached value`() {
        val recorder = GlyphStats2Recorder()
        val kern = Kern2(recorder)
        kern.put(16, 'a', 'b', 1.5)
        assertEquals(1.5, kern.kerning(16, 'a', 'b'), 1e-9)
        assertEquals(1L, recorder.snapshot().kernHits)
    }

    /** 正常：同键二次查询为命中。 */
    @Test
    fun `kern same key second lookup hits`() {
        val recorder = GlyphStats2Recorder()
        val kern = Kern2(recorder)
        kern.put(16, 'x', 'y', 2.0)
        kern.kerning(16, 'x', 'y')
        kern.kerning(16, 'x', 'y')
        assertEquals(1L, kern.size())
        assertEquals(2L, recorder.snapshot().kernHits)
    }

    /** 边界：前后字不同不串用同一缓存条目。 */
    @Test
    fun `kern different neighbors do not share entry`() {
        val kern = Kern2()
        kern.put(16, 'a', 'b', 2.0)
        assertEquals(0.0, kern.kerning(16, 'a', 'c'), 1e-9)
        assertEquals(0.0, kern.kerning(16, 'x', 'b'), 1e-9)
    }

    /** 非法：字号 ≤0 的字距键返 0，不写缓存。 */
    @Test
    fun `kern nonPositive size returns zero`() {
        val kern = Kern2()
        kern.put(0, 'a', 'b', 3.0)
        kern.put(-3, 'a', 'b', 3.0)
        assertEquals(0.0, kern.kerning(0, 'a', 'b'), 1e-9)
        assertEquals(0.0, kern.kerning(-3, 'a', 'b'), 1e-9)
        assertEquals(0L, kern.size())
    }

    /** 边界：无任何字距请求时命中率记 0，不除零。 */
    @Test
    fun `kern hit rate zero when no request`() {
        assertEquals(0.0, GlyphStats2.Empty.kernHitRate, 1e-9)
        assertEquals(0.0, GlyphStats2Recorder().snapshot().kernHitRate, 1e-9)
    }

    /** 正常：命中率 = 命中 / (命中 + 未命中)。 */
    @Test
    fun `kern hit rate reflects hits over requests`() {
        val recorder = GlyphStats2Recorder()
        recorder.recordKern(hit = true)
        recorder.recordKern(hit = true)
        recorder.recordKern(hit = false)
        assertEquals(2.0 / 3.0, recorder.snapshot().kernHitRate, 1e-9)
    }

    /** 边界：空快照四项归零，比率兜底为 0。 */
    @Test
    fun `stats empty is zeroed`() {
        val s = GlyphStats2.Empty
        assertEquals(0L, s.measures)
        assertEquals(0L, s.fallbacks)
        assertEquals(0L, s.kernHits)
        assertEquals(0L, s.kernMisses)
        assertEquals(0.0, s.fallbackRatio, 1e-9)
        assertEquals(0.0, s.kernHitRate, 1e-9)
    }
}
