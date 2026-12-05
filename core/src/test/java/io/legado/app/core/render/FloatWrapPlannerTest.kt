package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FloatWrapPlanner] 图文绕排避让规划单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：左 / 右贴边单行、跨两行、跨三行、图下恢复整行宽、挤压标记、图宽等于行宽、
 * 图宽超行宽拒绝（带超出量）、零高拒绝、行号负拒绝、超页界拒绝、跨行超上限拒绝、
 * 留白和超行宽拒绝、幂等、行序确定、多图不重叠采样、拒绝原因非空。单测只写不跑，留 B 段云端 CI 执行。
 */
class FloatWrapPlannerTest {

    /** 样例行宽：100 个抽象布局单位；页内 5 行。 */
    private val lineWidth = 100f
    private val pageLines = 5

    /** 构造行盒列表；行号按需传入，行宽统一取样例值。 */
    private fun lines(vararg nos: Int): List<FloatLineBox> =
        nos.map { FloatLineBox(lineNo = it, lineWidth = lineWidth) }

    /** 构造占位框；缺省贴左边、左右零留白、宽 40、高 60。 */
    private fun box(
        startLine: Int,
        spanLines: Int,
        width: Float = 40f,
        height: Float = 60f,
        anchor: FloatAnchorSide = FloatAnchorSide.LEFT,
        gapLeft: Float = 0f,
        gapRight: Float = 0f,
    ) = FloatImageBox(
        x = 0f,
        y = 0f,
        width = width,
        height = height,
        startLine = startLine,
        spanLines = spanLines,
        anchor = anchor,
        gapLeft = gapLeft,
        gapRight = gapRight,
    )

    /** 取已排布分支；类型不符时强转即失败，等价类型断言。 */
    private fun placed(state: FloatWrapState): FloatWrapState.Placed =
        state as FloatWrapState.Placed

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: FloatWrapState): FloatWrapState.Rejected =
        state as FloatWrapState.Rejected

    /** 按行号取区间；找不到即失败。 */
    private fun band(state: FloatWrapState, lineNo: Int): FloatTextBand =
        placed(state).bands.first { it.lineNo == lineNo }

    @Test
    fun `左贴边单行正文右绕左缩进等于图宽加右间隙`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, width = 40f, gapRight = 10f),
            lines(0),
            pageLines,
        )
        val band = band(state, 0)
        assertEquals(50f, band.leftIndent, 0f)
        assertEquals(0f, band.rightIndent, 0f)
        assertEquals(50f, band.usableWidth, 0f)
        assertFalse(placed(state).squeezed)
    }

    @Test
    fun `右贴边单行正文左绕右缩进等于图宽加左间隙`() {
        val state = FloatWrapPlanner.plan(
            box(
                startLine = 0,
                spanLines = 1,
                width = 40f,
                anchor = FloatAnchorSide.RIGHT,
                gapLeft = 10f,
            ),
            lines(0),
            pageLines,
        )
        val band = band(state, 0)
        assertEquals(0f, band.leftIndent, 0f)
        assertEquals(50f, band.rightIndent, 0f)
        assertEquals(50f, band.usableWidth, 0f)
    }

    @Test
    fun `跨两行两行均被图块占位`() {
        val state = FloatWrapPlanner.plan(box(startLine = 1, spanLines = 2), lines(0, 1, 2), pageLines)
        val bands = placed(state).bands
        assertEquals(3, bands.size)
        assertEquals(40f, band(state, 1).leftIndent, 0f)
        assertEquals(40f, band(state, 2).leftIndent, 0f)
    }

    @Test
    fun `跨三行三行均被图块占位`() {
        val state = FloatWrapPlanner.plan(box(startLine = 0, spanLines = 3), lines(0, 1, 2, 3), pageLines)
        val bands = placed(state).bands
        assertEquals(4, bands.size)
        assertTrue(bands.filter { it.leftIndent > 0f }.map { it.lineNo } == listOf(0, 1, 2))
    }

    @Test
    fun `图片下方行恢复整行宽左右缩进为零`() {
        val state = FloatWrapPlanner.plan(box(startLine = 0, spanLines = 1), lines(0, 1), pageLines)
        val below = band(state, 1)
        assertEquals(0f, below.leftIndent, 0f)
        assertEquals(0f, below.rightIndent, 0f)
        assertEquals(lineWidth, below.usableWidth, 0f)
    }

    @Test
    fun `可用宽小于最小留白阈值显式标记挤压行`() {
        // 图宽 99.9 留下 0.1 可用宽，小于最小留白阈值 0.5，落挤压标记（图宽仍未超行宽，不拒绝）。
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, width = 99.9f),
            lines(0),
            pageLines,
        )
        val placed = placed(state)
        assertTrue(placed.squeezed)
        assertEquals(listOf(0), placed.squeezedLines)
        assertTrue(band(state, 0).usableWidth < FloatWrapThresholds.MIN_SIDE_GAP)
    }

    @Test
    fun `图片宽等于行宽落定可用宽为零并标记挤压不拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, width = lineWidth),
            lines(0),
            pageLines,
        )
        val placed = placed(state)
        assertEquals(0f, band(state, 0).usableWidth, 0f)
        assertTrue(placed.squeezed)
    }

    @Test
    fun `图片宽超行宽整块拒绝并携带超出量`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, width = 120f),
            lines(0),
            pageLines,
        )
        val rejected = rejected(state)
        assertEquals(FloatWrapRejectReason.IMAGE_WIDTH_EXCEEDS_LINE_WIDTH, rejected.reasonCode)
        assertEquals(20f, rejected.excessWidth, 0f)
        assertTrue(rejected.reason.isNotBlank())
        assertTrue(rejected.reason.contains("120"))
    }

    @Test
    fun `图片高为零拒绝原因非空`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, height = 0f),
            lines(0),
            pageLines,
        )
        val rejected = rejected(state)
        assertEquals(FloatWrapRejectReason.IMAGE_HEIGHT_ZERO, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `图片高为负拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, height = -4f),
            lines(0),
            pageLines,
        )
        assertEquals(FloatWrapRejectReason.IMAGE_HEIGHT_ZERO, rejected(state).reasonCode)
    }

    @Test
    fun `起始行号为负拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = -1, spanLines = 1),
            lines(0),
            pageLines,
        )
        assertEquals(FloatWrapRejectReason.LINE_NUMBER_NEGATIVE, rejected(state).reasonCode)
    }

    @Test
    fun `行区间末行超页界拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 4, spanLines = 2),
            lines(0, 1, 2, 3, 4),
            pageLines,
        )
        val rejected = rejected(state)
        assertEquals(FloatWrapRejectReason.RANGE_EXCEEDS_PAGE_BOUND, rejected.reasonCode)
        assertTrue(rejected.reason.contains("4..5"))
    }

    @Test
    fun `起始行号落在页界之外拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 5, spanLines = 1),
            lines(0, 1, 2, 3, 4),
            pageLines,
        )
        assertEquals(FloatWrapRejectReason.RANGE_EXCEEDS_PAGE_BOUND, rejected(state).reasonCode)
    }

    @Test
    fun `占位跨行超上限拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 4),
            lines(0, 1, 2, 3),
            pageLines,
        )
        assertEquals(FloatWrapRejectReason.SPAN_EXCEEDS_MAX, rejected(state).reasonCode)
    }

    @Test
    fun `占位跨行零行拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 0),
            lines(0),
            pageLines,
        )
        assertEquals(FloatWrapRejectReason.SPAN_EXCEEDS_MAX, rejected(state).reasonCode)
    }

    @Test
    fun `左右留白之和超行宽拒绝`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 0, spanLines = 1, gapLeft = 60f, gapRight = 50f),
            lines(0),
            pageLines,
        )
        val rejected = rejected(state)
        assertEquals(FloatWrapRejectReason.SIDE_GAP_SUM_EXCEEDS_LINE_WIDTH, rejected.reasonCode)
        assertTrue(rejected.reason.contains("110"))
    }

    @Test
    fun `重复规划状态字段与事件序列逐项相等幂等`() {
        val input = box(startLine = 1, spanLines = 2, width = 36f, gapRight = 8f)
        val first = FloatWrapPlanner.planWithEvents(input, lines(0, 1, 2), pageLines)
        val second = FloatWrapPlanner.planWithEvents(input, lines(0, 1, 2), pageLines)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    @Test
    fun `输出区间按行号升序不依赖输入次序`() {
        val state = FloatWrapPlanner.plan(
            box(startLine = 1, spanLines = 2),
            lines(2, 0, 1),
            pageLines,
        )
        assertEquals(listOf(0, 1, 2), placed(state).bands.map { it.lineNo })
    }

    @Test
    fun `多图采样占位行区间互不相交`() {
        val first = FloatWrapPlanner.plan(box(startLine = 0, spanLines = 1), lines(0, 1, 2, 3), pageLines)
        val second = FloatWrapPlanner.plan(
            box(startLine = 2, spanLines = 1, anchor = FloatAnchorSide.RIGHT),
            lines(0, 1, 2, 3),
            pageLines,
        )
        val occupiedA = placed(first).bands.filter { it.leftIndent > 0f || it.rightIndent > 0f }.map { it.lineNo }
        val occupiedB = placed(second).bands.filter { it.leftIndent > 0f || it.rightIndent > 0f }.map { it.lineNo }
        assertTrue(occupiedA.intersect(occupiedB).isEmpty())
        assertEquals(listOf(0), occupiedA)
        assertEquals(listOf(2), occupiedB)
    }

    @Test
    fun `事件序列记录收到输入与落定结论`() {
        val outcome = FloatWrapPlanner.planWithEvents(box(startLine = 0, spanLines = 1), lines(0), pageLines)
        assertTrue(outcome.events.first() is FloatWrapEvent.ImageBoxReceived)
        assertTrue(outcome.events[1] is FloatWrapEvent.LineBoxesReceived)
        assertTrue(outcome.events.last() is FloatWrapEvent.DecisionRecorded)
    }
}
