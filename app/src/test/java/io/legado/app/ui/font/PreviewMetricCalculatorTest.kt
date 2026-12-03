package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体预览行高与基线度量状态机单测（WB243）。
 *
 * 覆盖：主路径行框高 / 上伸下延 / 基线落位 / 行间距 / leading 对半拆分、状态迁移与幂等、
 * 常量锚点、字号档边界，以及六类拒绝分支（字号非正、上伸下延为负、行距倍数小于 1、
 * 字号超上限、字形行高小于字号、基线落到行框外）的结构化原因与入参快照回传。
 * 纯 JVM 驱动 [PreviewMetricCalculator]，不依赖 Robolectric 与 Android 框架。
 */
class PreviewMetricCalculatorTest {

    private companion object {
        const val DELTA = 1e-4f
        const val SIZE = 18f
        const val ASCENT_RATIO = 0.88f
        const val DESCENT_RATIO = 0.12f
        const val SPACING = 1.8f
    }

    private fun measure(
        size: Float = SIZE,
        ascent: Float = ASCENT_RATIO,
        descent: Float = DESCENT_RATIO,
        spacing: Float = SPACING,
    ): PreviewMetricState = PreviewMetricCalculator.measure(size, ascent, descent, spacing)

    private fun measured(
        size: Float = SIZE,
        ascent: Float = ASCENT_RATIO,
        descent: Float = DESCENT_RATIO,
        spacing: Float = SPACING,
    ): PreviewMetric {
        val state = measure(size, ascent, descent, spacing)
        assertTrue("应落已度量态，实际：$state", state is PreviewMetricState.Measured)
        return (state as PreviewMetricState.Measured).metrics
    }

    // ---------- 主路径：度量值 ----------

    @Test
    fun `line box height equals font size times spacing ratio`() {
        val metrics = measured()

        assertEquals(SIZE * SPACING, metrics.lineBoxHeight, DELTA)
    }

    @Test
    fun `ascent and descent scale with ratios`() {
        val metrics = measured()

        assertEquals(SIZE * ASCENT_RATIO, metrics.ascent, DELTA)
        assertEquals(SIZE * DESCENT_RATIO, metrics.descent, DELTA)
    }

    @Test
    fun `glyph line height equals ascent plus descent`() {
        val metrics = measured()

        assertEquals(metrics.ascent + metrics.descent, metrics.glyphLineHeight, DELTA)
    }

    @Test
    fun `baseline offset sits inside line box above descent`() {
        val metrics = measured()

        assertTrue(metrics.baselineOffsetFromTop >= 0f)
        assertTrue(metrics.baselineOffsetFromTop + metrics.descent <= metrics.lineBoxHeight + DELTA)
    }

    @Test
    fun `line gap equals box minus glyph height`() {
        val metrics = measured()

        assertEquals(metrics.lineBoxHeight - metrics.glyphLineHeight, metrics.lineGap, DELTA)
    }

    @Test
    fun `leading splits equally above and below glyph`() {
        val metrics = measured()

        assertEquals(metrics.lineGap / 2f, metrics.topLeading, DELTA)
        assertEquals(metrics.lineGap / 2f, metrics.bottomLeading, DELTA)
        assertEquals(metrics.topLeading, metrics.bottomLeading, DELTA)
    }

    @Test
    fun `baseline offset equals top leading plus ascent`() {
        val metrics = measured()

        assertEquals(metrics.topLeading + metrics.ascent, metrics.baselineOffsetFromTop, DELTA)
    }

    // ---------- 状态迁移与幂等 ----------

    @Test
    fun `reduce from idle produces measured state`() {
        val event = PreviewMetricEvent.MeasureRequested(SIZE, ASCENT_RATIO, DESCENT_RATIO, SPACING)
        val state = PreviewMetricCalculator.reduce(PreviewMetricState.Idle, event)

        assertTrue(state is PreviewMetricState.Measured)
    }

    @Test
    fun `same input repeats equal metrics`() {
        val first = measured()
        val second = measured()

        assertEquals(first, second)
    }

    @Test
    fun `default constants match spec anchors`() {
        assertEquals(18f, PreviewMetricCalculator.DEFAULT_BODY_SIZE_SP, DELTA)
        assertEquals(1.8f, PreviewMetricCalculator.DEFAULT_LINE_SPACING_RATIO, DELTA)
    }

    @Test
    fun `upper boundary size thirty two accepted`() {
        val state = measure(size = 32f)

        assertTrue(state is PreviewMetricState.Measured)
    }

    // ---------- 拒绝分支：六类 ----------

    @Test
    fun `zero font size rejected as non positive`() {
        val state = measure(size = 0f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.NON_POSITIVE_FONT_SIZE,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `negative font size rejected as non positive`() {
        val state = measure(size = -4f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.NON_POSITIVE_FONT_SIZE,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `negative ascent ratio rejected as negative extent`() {
        val state = measure(ascent = -0.1f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.NEGATIVE_EXTENT_RATIO,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `negative descent ratio rejected as negative extent`() {
        val state = measure(descent = -0.2f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.NEGATIVE_EXTENT_RATIO,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `spacing ratio below one rejected`() {
        val state = measure(spacing = 0.99f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.LINE_SPACING_BELOW_ONE,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `zero spacing ratio rejected`() {
        val state = measure(spacing = 0f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.LINE_SPACING_BELOW_ONE,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `font size above upper bound rejected`() {
        val state = measure(size = 33f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.FONT_SIZE_ABOVE_UPPER_BOUND,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `glyph line height below font size rejected`() {
        val state = measure(ascent = 0.4f, descent = 0.4f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.LINE_HEIGHT_BELOW_FONT_SIZE,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `baseline outside line box rejected`() {
        // 上伸比例 2.0：字形上顶远超字身，基线连同下延落到行框底之外。
        val state = measure(ascent = 2.0f, descent = 0.1f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.BASELINE_OUTSIDE_LINE_BOX,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    // ---------- 拒绝态契约：快照回传、无 null 度量 ----------

    @Test
    fun `rejected state carries original snapshot values`() {
        val state = measure(size = 33f, ascent = 0.88f, descent = 0.12f, spacing = 1.8f)
        val rejected = state as PreviewMetricState.Rejected

        assertEquals(33f, rejected.snapshot.fontSizeSp, DELTA)
        assertEquals(0.88f, rejected.snapshot.ascentRatio, DELTA)
        assertEquals(0.12f, rejected.snapshot.descentRatio, DELTA)
        assertEquals(1.8f, rejected.snapshot.lineSpacingRatio, DELTA)
    }

    @Test
    fun `rejected state detail is non blank and metrics absent`() {
        val state = measure(size = -1f)
        val rejected = state as PreviewMetricState.Rejected

        assertTrue(rejected.detail.isNotBlank())
        assertFalse(state is PreviewMetricState.Measured)
    }
}
