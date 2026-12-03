package io.legado.app.core.text.layout.inspect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版面观感体检内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：居中偏差按版心实测算、行距极差/左右留白差/注区咬合差/字号档数与极差
 * 越限检出、空页跳过不计偏差、偏差带页序与实测值、整章取各指标最大页、两档结论分界、
 * 全在容差内可接受、统计与输入一致、等于容差不判越限。每条用例标注改坏哪条生产规则会让它红。
 */
class InspectTest {

    /** 夹具容差：居中 2、行距极差 2、留白差 4、咬合差 1、字号档数 2、字号极差 4（px）。 */
    private val tolerances = Tolerances(
        centerOffsetMax = 2f,
        lineHeightRangeMax = 2f,
        sideMarginGapMax = 4f,
        noteFitGapMax = 1f,
        maxFontTiers = 2,
        fontSpreadMax = 4f,
    )

    /** 夹具：一页；默认四向留白对称、两行等高、无注区、单字号，全部落在容差内。 */
    private fun page(
        ordinal: Int,
        empty: Boolean = false,
        marginLeft: Float = 20f,
        marginRight: Float = 20f,
        marginTop: Float = 20f,
        marginBottom: Float = 20f,
        lineHeights: List<Float> = listOf(20f, 20f),
        noteAreaHeight: Float = 0f,
        fontSizes: Set<Float> = setOf(20f),
    ): PageSnapshot = PageSnapshot(
        ordinal = ordinal,
        empty = empty,
        rect = Rect(marginLeft, marginTop, 300f, 400f),
        firstLineY = marginTop,
        lastLineY = marginTop + lineHeights.sum(),
        lineHeights = lineHeights,
        marginLeft = marginLeft,
        marginRight = marginRight,
        marginTop = marginTop,
        marginBottom = marginBottom,
        noteAreaHeight = noteAreaHeight,
        figures = emptyList(),
        fontSizes = fontSizes,
    )

    @Test
    fun `居中偏差按版心实测算出`() {
        // 改坏：居中偏差按留白差直取，或漏除二 → 本用例红。
        // 左 10 右 20，页宽 330，版心中心偏 5（=|10-20|/2），超上限 2。
        val result = Inspector.inspect(listOf(page(0, marginLeft = 10f, marginRight = 20f)), tolerances)
        val d = result.deviations.single { it.metric == Metric.CENTER_OFFSET }
        assertEquals(0, d.pageOrdinal)
        assertEquals(5f, d.actual, 1e-6f)
        assertEquals(2f, d.allowed, 1e-6f)
    }

    @Test
    fun `行距极差超容差检出`() {
        // 改坏：极差认成最大行高，或单行也参与折算 → 本用例红。
        val result = Inspector.inspect(listOf(page(0, lineHeights = listOf(20f, 26f))), tolerances)
        val d = result.deviations.single { it.metric == Metric.LINE_HEIGHT_RANGE }
        assertEquals(6f, d.actual, 1e-6f)
        assertEquals(2f, d.allowed, 1e-6f)
    }

    @Test
    fun `左右留白差超容差检出`() {
        // 改坏：留白差漏取绝对值，或与居中偏差口径混用 → 本用例红。
        val result = Inspector.inspect(listOf(page(0, marginLeft = 10f, marginRight = 20f)), tolerances)
        val d = result.deviations.single { it.metric == Metric.SIDE_MARGIN_GAP }
        assertEquals(10f, d.actual, 1e-6f)
        assertEquals(4f, d.allowed, 1e-6f)
    }

    @Test
    fun `注区咬合差检出`() {
        // 改坏：咬合差取余数不取最近倍数，或无注区也参与折算 → 本用例红。
        // 正文行高 14，注区高 30：30 = 2×14 + 2，距最近整数倍余量 2，超上限 1。
        val result = Inspector.inspect(
            listOf(page(0, lineHeights = listOf(14f, 14f), noteAreaHeight = 30f)),
            tolerances,
        )
        val d = result.deviations.single { it.metric == Metric.NOTE_FIT_GAP }
        assertEquals(2f, d.actual, 1e-6f)
        assertEquals(1f, d.allowed, 1e-6f)
    }

    @Test
    fun `字号档数与正文行高差检出`() {
        // 改坏：档数不计入偏差，或极差取最大字号不减最小字号 → 本用例红。
        // 三档字号 18/14/12：档数 3 超上限 2；极差 6 超上限 4。
        val result = Inspector.inspect(
            listOf(page(0, lineHeights = listOf(18f, 18f), fontSizes = setOf(18f, 14f, 12f))),
            tolerances,
        )
        val tier = result.deviations.single { it.metric == Metric.FONT_TIER_SPREAD && it.actual == 3f }
        val spread = result.deviations.single { it.metric == Metric.FONT_TIER_SPREAD && it.actual == 6f }
        assertEquals(2, tier.allowed.toInt())
        assertEquals(4f, spread.allowed, 1e-6f)
    }

    @Test
    fun `空页跳过且不计偏差`() {
        // 改坏：空页也跑指标，或空页计入检查页数 → 本用例红。
        val result = Inspector.inspect(listOf(PageSnapshot.empty(0)), tolerances)
        assertTrue(result.deviations.isEmpty())
        assertEquals(0, result.stats.inspectedPages)
        assertEquals(1, result.stats.emptyPages)
        assertEquals(ChapterSummary.Conclusion.ACCEPTABLE, result.summary.conclusion)
    }

    @Test
    fun `偏差带页序与实测值`() {
        // 改坏：偏差丢页序，或实测值回贴容差 → 本用例红。
        val pages = listOf(
            page(0, marginLeft = 10f, marginRight = 20f),
            page(1, lineHeights = listOf(20f, 26f)),
        )
        val result = Inspector.inspect(pages, tolerances)
        val side = result.deviations.first { it.metric == Metric.SIDE_MARGIN_GAP }
        val range = result.deviations.first { it.metric == Metric.LINE_HEIGHT_RANGE }
        assertEquals(0, side.pageOrdinal)
        assertEquals(10f, side.actual, 1e-6f)
        assertEquals(1, range.pageOrdinal)
        assertEquals(6f, range.actual, 1e-6f)
    }

    @Test
    fun `整章取各指标最大页`() {
        // 改坏：聚合取到最小偏差页，或并列时页序不稳定 → 本用例红。
        val pages = listOf(
            page(0, marginLeft = 17f, marginRight = 23f),  // 留白差 6
            page(1, marginLeft = 14f, marginRight = 26f),  // 留白差 12
        )
        val result = Inspector.inspect(pages, tolerances)
        val worst = result.summary.worstByMetric[Metric.SIDE_MARGIN_GAP]
        requireNotNull(worst)
        assertEquals(1, worst.pageOrdinal)
        assertEquals(12f, worst.actual, 1e-6f)
    }

    @Test
    fun `两档结论分界正确`() {
        // 改坏：零偏差也转人工，或有偏差仍判可接受 → 本用例红。
        val clean = Inspector.inspect(listOf(page(0)), tolerances)
        assertEquals(ChapterSummary.Conclusion.ACCEPTABLE, clean.summary.conclusion)

        val dirty = Inspector.inspect(listOf(page(0, lineHeights = listOf(20f, 26f))), tolerances)
        assertEquals(ChapterSummary.Conclusion.NEEDS_REVIEW, dirty.summary.conclusion)
        assertEquals(1, dirty.summary.deviatingPageCount)
    }

    @Test
    fun `全在容差内给可接受`() {
        // 改坏：边界内也记偏差，或命中表残留空键 → 本用例红。
        val result = Inspector.inspect(
            listOf(page(0), page(1, lineHeights = listOf(20f, 20f), fontSizes = setOf(20f, 18f))),
            tolerances,
        )
        assertEquals(ChapterSummary.Conclusion.ACCEPTABLE, result.summary.conclusion)
        assertEquals(0, result.stats.deviationCount)
        assertTrue(result.stats.hitsByMetric.isEmpty())
        assertNull(result.summary.worstByMetric[Metric.LINE_HEIGHT_RANGE])
    }

    @Test
    fun `统计与输入一致`() {
        // 改坏：空页计入检查页数，或命中次数与偏差清单对不上 → 本用例红。
        val pages = listOf(
            page(0, marginLeft = 10f, marginRight = 20f),   // 居中 5 + 留白差 10
            page(1, lineHeights = listOf(20f, 26f)),          // 行距极差 6
            page(2),                                           // 干净页
            PageSnapshot.empty(3),                             // 空页
        )
        val result = Inspector.inspect(pages, tolerances)
        assertEquals(3, result.stats.inspectedPages)
        assertEquals(1, result.stats.emptyPages)
        assertEquals(3, result.stats.deviationCount)
        assertEquals(1, result.stats.hitsByMetric[Metric.CENTER_OFFSET])
        assertEquals(1, result.stats.hitsByMetric[Metric.SIDE_MARGIN_GAP])
        assertEquals(1, result.stats.hitsByMetric[Metric.LINE_HEIGHT_RANGE])
        assertEquals(2, result.summary.deviatingPageCount)
        assertFalse(result.deviations.any { it.pageOrdinal == 3 })
    }

    @Test
    fun `边界等于容差不判越限`() {
        // 改坏：比较口径用 ≥ 把边界值也判越限 → 本用例红。
        // 留白差恰为 4、行距极差恰为 2，等于容差，应留在可接受档。
        val result = Inspector.inspect(
            listOf(
                page(0, marginLeft = 18f, marginRight = 22f, lineHeights = listOf(20f, 22f)),
            ),
            tolerances,
        )
        assertTrue(result.deviations.none {
            it.metric == Metric.SIDE_MARGIN_GAP || it.metric == Metric.LINE_HEIGHT_RANGE
        })
        assertEquals(ChapterSummary.Conclusion.ACCEPTABLE, result.summary.conclusion)
    }
}
