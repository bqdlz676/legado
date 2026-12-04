package io.legado.app.core.a2.render2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * render2 三件（StrokeParamDeriver / PaintSpecWalker / RenderStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：线宽 = 基数 × 缩放并夹到 [min,max]；透明度夹到 [0,1]；
 * 步长 = 视口短边 / (缩放 × 密度)；退化输入记 Invalid 走兜底值，不抛异常、不返回 null。
 */
class Render2BatchTest {

    /** 正常：线宽基数 2、缩放 1，落在区间内原值返回。 */
    @Test
    fun lineWidthKeptInRange() {
        val out = StrokeParamDeriver.deriveLineWidth(2.0, 1.0, 1.0, 8.0)
        assertEquals(2.0, out.value, 1e-9)
        assertEquals(PaintState.Assumed, out.state)
    }

    /** 边界：线宽低于下限夹取到 minWidth，记 Clamped。 */
    @Test
    fun lineWidthClampedLow() {
        val out = StrokeParamDeriver.deriveLineWidth(0.5, 1.0, 1.0, 8.0)
        assertEquals(1.0, out.value, 1e-9)
        assertEquals(PaintState.Clamped, out.state)
    }

    /** 边界：线宽高于上限夹取到 maxWidth，记 Clamped。 */
    @Test
    fun lineWidthClampedHigh() {
        val out = StrokeParamDeriver.deriveLineWidth(10.0, 2.0, 1.0, 8.0)
        assertEquals(8.0, out.value, 1e-9)
        assertEquals(PaintState.Clamped, out.state)
    }

    /** 非法：基数为负判 Invalid，兜底 0，不抛异常。 */
    @Test
    fun lineWidthNegativeBaseIsInvalid() {
        val out = StrokeParamDeriver.deriveLineWidth(-1.0, 1.0, 1.0, 8.0)
        assertEquals(0.0, out.value, 1e-9)
        assertEquals(PaintState.Invalid, out.state)
    }

    /** 非法：区间颠倒（max < min）判 Invalid。 */
    @Test
    fun lineWidthReversedIntervalIsInvalid() {
        val out = StrokeParamDeriver.deriveLineWidth(2.0, 1.0, 8.0, 1.0)
        assertEquals(PaintState.Invalid, out.state)
    }

    /** 正常：透明度 0.8 区间内原值返回。 */
    @Test
    fun alphaKeptInRange() {
        val out = StrokeParamDeriver.deriveAlpha(0.8)
        assertEquals(0.8, out.value, 1e-9)
        assertEquals(PaintState.Assumed, out.state)
    }

    /** 边界：透明度高于 1 夹取到 1，记 Clamped。 */
    @Test
    fun alphaClampedHigh() {
        val out = StrokeParamDeriver.deriveAlpha(1.4)
        assertEquals(1.0, out.value, 1e-9)
        assertEquals(PaintState.Clamped, out.state)
    }

    /** 非法：透明度 NaN 判 Invalid，兜底 0。 */
    @Test
    fun nanAlphaIsInvalid() {
        val out = StrokeParamDeriver.deriveAlpha(Double.NaN)
        assertEquals(0.0, out.value, 1e-9)
        assertEquals(PaintState.Invalid, out.state)
    }

    /** 正常：视口 100、缩放 2、密度 1，步长推导为 50。 */
    @Test
    fun sampleStepNormal() {
        val out = StrokeParamDeriver.deriveSampleStep(100.0, 2.0, 1.0)
        assertEquals(50.0, out.value, 1e-9)
        assertEquals(PaintState.Assumed, out.state)
    }

    /** 非法：视口尺寸非正判 Invalid，兜底步长 1.0，不抛异常。 */
    @Test
    fun sampleStepNonPositiveViewportIsInvalid() {
        val out = StrokeParamDeriver.deriveSampleStep(0.0, 2.0, 1.0)
        assertEquals(1.0, out.value, 1e-9)
        assertEquals(PaintState.Invalid, out.state)
    }

    /** 汇总：任一项 Invalid 整套记 Invalid，兜底值沿用各项结果。 */
    @Test
    fun specAggregateInvalidPropagates() {
        val spec = StrokeParamDeriver.deriveSpec(
            baseWidth = 2.0,
            zoom = 1.0,
            minWidth = 1.0,
            maxWidth = 8.0,
            opacity = Double.NaN,
            viewportSize = 100.0,
            density = 1.0,
        )
        assertEquals(PaintState.Invalid, spec.state)
        assertEquals(0.0, spec.alpha, 1e-9)
    }

    /** 第二支路：行走器拆出线宽、透明度、步长三条入口，标签顺序固定。 */
    @Test
    fun walkerProducesThreeEntries() {
        val spec = StrokeParamDeriver.deriveSpec(2.0, 1.0, 1.0, 8.0, 0.8, 100.0, 1.0)
        val entries = PaintSpecWalker.walk(spec)
        assertEquals(3, entries.size)
        assertEquals(PaintSpecWalker.ENTRY_WIDTH, entries[0].label)
        assertEquals(PaintSpecWalker.ENTRY_ALPHA, entries[1].label)
        assertEquals(PaintSpecWalker.ENTRY_STEP, entries[2].label)
    }

    /** 第二支路：tally 固定返回三态键，按条目状态计数。 */
    @Test
    fun walkerTallyCountsStates() {
        val spec = StrokeParamDeriver.deriveSpec(2.0, 1.0, 1.0, 8.0, 1.4, 100.0, 1.0)
        val entries = PaintSpecWalker.walk(spec)
        val tally = PaintSpecWalker.tally(entries)
        assertEquals(3, tally.values.sum())
        assertTrue(tally.getValue(PaintState.Clamped) >= 1)
    }

    /** 边界：视口宽高非法时 deriveEntries 仍返回三条兜底项，不抛异常、不空表。 */
    @Test
    fun deriveEntriesFallbackOnBadViewport() {
        val entries = PaintSpecWalker.deriveEntries(
            viewportWidth = -1.0,
            viewportHeight = 100.0,
            zoom = 1.0,
            baseWidth = 2.0,
            minWidth = 1.0,
            maxWidth = 8.0,
            opacity = 0.8,
            density = 1.0,
        )
        assertEquals(3, entries.size)
        assertTrue(entries.all { it.value >= 0.0 })
    }

    /** 正常：画像累加器归类套数并摊算平均线宽，空基线各字段归零。 */
    @Test
    fun statsRecorderAccumulatesAndEmptyBaseline() {
        val recorder = RenderStatsRecorder()
        recorder.recordSpec(StrokeParamDeriver.deriveSpec(2.0, 1.0, 1.0, 8.0, 0.8, 100.0, 1.0))
        recorder.recordSpec(StrokeParamDeriver.deriveSpec(10.0, 2.0, 1.0, 8.0, 1.4, 100.0, 1.0))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.derivationCount)
        assertTrue(stats.clampedCount >= 1)
        assertTrue(stats.avgLineWidth > 0.0)
        assertTrue(stats.minSampleStep > 0.0)
        assertEquals(0L, RenderStats.Empty.derivationCount)
        assertEquals(0.0, RenderStats.Empty.avgLineWidth, 1e-9)
    }
}
