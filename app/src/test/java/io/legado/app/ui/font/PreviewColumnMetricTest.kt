package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖排列框度量单测（B-S2，对齐切片-09:7 列间距 = 字号 × 2.5）。
 *
 * 覆盖：竖排主路径字面宽 / 列间距 / 列框占格、方向分型、事件迁移、横排口径不产出列框，
 * 以及列间距倍数越界、字号非正、上伸为负、字号超上限四类拒绝分支的结构化原因与快照回传。
 * 纯 JVM 驱动 [PreviewMetricCalculator]，不依赖 Robolectric 与 Android 框架。
 */
class PreviewColumnMetricTest {

    private companion object {
        const val DELTA = 1e-4f
        const val SIZE = 18f
        const val ASCENT_RATIO = 0.88f
        const val DESCENT_RATIO = 0.12f
        const val SPACING = 1.8f
        const val COLUMN_GAP_RATIO = 2.5f
    }

    private fun measureVertical(
        size: Float = SIZE,
        ascent: Float = ASCENT_RATIO,
        descent: Float = DESCENT_RATIO,
        spacing: Float = SPACING,
        gapRatio: Float = COLUMN_GAP_RATIO,
    ): PreviewMetricState = PreviewMetricCalculator.measureVertical(
        fontSizeSp = size,
        ascentRatio = ascent,
        descentRatio = descent,
        lineSpacingRatio = spacing,
        columnGapRatio = gapRatio,
    )

    private fun measuredColumn(state: PreviewMetricState): PreviewColumnMetric {
        assertTrue("应落已度量态，实际：$state", state is PreviewMetricState.Measured)
        val measured = state as PreviewMetricState.Measured
        assertTrue("竖排应带列框度量", measured.column != null)
        return measured.column!!
    }

    // ---------- 主路径：竖排列框 ----------

    @Test
    fun `column advance equals square glyph width times one`() {
        val column = measuredColumn(measureVertical())

        assertEquals(SIZE, column.columnAdvanceSp, DELTA)
    }

    @Test
    fun `column gap equals font size times spec ratio`() {
        val column = measuredColumn(measureVertical())

        assertEquals(SIZE * COLUMN_GAP_RATIO, column.columnGapSp, DELTA)
        assertEquals(COLUMN_GAP_RATIO, column.columnGapRatio, DELTA)
    }

    @Test
    fun `column box width equals advance plus gap`() {
        val column = measuredColumn(measureVertical())

        assertEquals(column.columnAdvanceSp + column.columnGapSp, column.columnBoxWidth, DELTA)
    }

    @Test
    fun `vertical metric carries vertical orientation`() {
        val state = measureVertical()
        val measured = state as PreviewMetricState.Measured

        assertEquals(TextOrientation.VERTICAL, measured.metrics.orientation)
    }

    @Test
    fun `reduce via column event produces vertical measured state`() {
        val event = PreviewMetricEvent.ColumnMeasureRequested(
            fontSizeSp = SIZE,
            ascentRatio = ASCENT_RATIO,
            descentRatio = DESCENT_RATIO,
            lineSpacingRatio = SPACING,
            columnGapRatio = COLUMN_GAP_RATIO,
        )
        val state = PreviewMetricCalculator.reduce(PreviewMetricState.Idle, event)

        assertTrue(state is PreviewMetricState.Measured)
        assertTrue((state as PreviewMetricState.Measured).column != null)
    }

    @Test
    fun `horizontal measured state carries no column metric`() {
        val state = PreviewMetricCalculator.measure(SIZE, ASCENT_RATIO, DESCENT_RATIO, SPACING)
        val measured = state as PreviewMetricState.Measured

        assertNull(measured.column)
        assertEquals(TextOrientation.HORIZONTAL, measured.metrics.orientation)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `column gap ratio below one rejected`() {
        val state = measureVertical(gapRatio = 0.9f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.COLUMN_GAP_RATIO_BELOW_MIN,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `rejected vertical snapshot keeps column gap ratio`() {
        val state = measureVertical(gapRatio = 0.5f)
        val rejected = state as PreviewMetricState.Rejected

        assertEquals(0.5f, rejected.snapshot.columnGapRatio!!, DELTA)
        assertEquals(SIZE, rejected.snapshot.fontSizeSp, DELTA)
    }

    @Test
    fun `non positive font size rejected in vertical mode`() {
        val state = measureVertical(size = 0f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.NON_POSITIVE_FONT_SIZE,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `negative ascent ratio rejected in vertical mode`() {
        val state = measureVertical(ascent = -0.1f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.NEGATIVE_EXTENT_RATIO,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `font size above upper bound rejected in vertical mode`() {
        val state = measureVertical(size = 33f)

        assertTrue(state is PreviewMetricState.Rejected)
        assertEquals(
            MetricRejectReason.FONT_SIZE_ABOVE_UPPER_BOUND,
            (state as PreviewMetricState.Rejected).reason,
        )
    }

    @Test
    fun `same vertical input repeats equal column metric`() {
        val first = measuredColumn(measureVertical())
        val second = measuredColumn(measureVertical())

        assertEquals(first, second)
    }
}
