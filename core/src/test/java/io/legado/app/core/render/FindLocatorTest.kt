package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FindLocator] 页内命中定位单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：首行 / 中间行 / 末行命中、行边界归属后一行、行内比例折算、偏移夹取、下一处 / 上一处
 * 推进、末处向前环绕、首处向后环绕、单命中环绕回自身、零命中空白态、布局空 / 行高非正 / 区间
 * 倒置 / 命中越界 / 超上限 / 游标越界拒绝、可视区判定、幂等、事件序列确定序。单测只写不跑，
 * 留 B 段云端 CI 执行。
 */
class FindLocatorTest {

    /** 夹具：三行各 10 字符，行高 20、行后间距 4（末行无间距），正文总长 30。 */
    private val layout = FindLayout(
        lines = listOf(
            FindLine(startOffset = 0, endOffset = 10, height = 20f, gap = 4f),
            FindLine(startOffset = 10, endOffset = 20, height = 20f, gap = 4f),
            FindLine(startOffset = 20, endOffset = 30, height = 20f, gap = 0f),
        ),
    )

    private fun hit(start: Int, end: Int, index: Int) = FindHit(start = start, end = end, index = index)

    /** 三条合法命中：行首 / 行中 / 行末各一处。 */
    private val hits = listOf(hit(2, 3, 0), hit(12, 13, 1), hit(25, 26, 2))

    /** 取已定位分支；类型不符即失败。 */
    private fun located(state: FindLocatorState): FindLocatorState.Located =
        state as FindLocatorState.Located

    /** 取已环绕分支；类型不符即失败。 */
    private fun wrapped(state: FindLocatorState): FindLocatorState.Wrapped =
        state as FindLocatorState.Wrapped

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: FindLocatorState): FindLocatorState.Rejected =
        state as FindLocatorState.Rejected

    @Test
    fun `首行命中落首行锚点`() {
        val state = FindLocator.locateWithEvents(layout, hits, cursor = 0).state
        val anchor = located(state).anchor
        assertEquals(0, anchor.lineIndex)
        assertEquals(0.0, anchor.lineTop.toDouble(), 1e-6)
        assertEquals(0.2, anchor.ratioInLine.toDouble(), 1e-6)
        assertEquals(4.0, anchor.lineOffset.toDouble(), 1e-6)
        assertEquals(4.0, anchor.verticalOffset.toDouble(), 1e-6)
    }

    @Test
    fun `中间行命中落中间行锚点`() {
        val state = FindLocator.locateWithEvents(layout, hits, cursor = 1).state
        val anchor = located(state).anchor
        assertEquals(1, anchor.lineIndex)
        assertEquals(24.0, anchor.lineTop.toDouble(), 1e-6)
        assertEquals(0.2, anchor.ratioInLine.toDouble(), 1e-6)
        assertEquals(4.0, anchor.lineOffset.toDouble(), 1e-6)
        assertEquals(28.0, anchor.verticalOffset.toDouble(), 1e-6)
    }

    @Test
    fun `末行命中落末行锚点`() {
        val state = FindLocator.locateWithEvents(layout, hits, cursor = 2).state
        val anchor = located(state).anchor
        assertEquals(2, anchor.lineIndex)
        assertEquals(48.0, anchor.lineTop.toDouble(), 1e-6)
        assertEquals(0.5, anchor.ratioInLine.toDouble(), 1e-6)
        assertEquals(10.0, anchor.lineOffset.toDouble(), 1e-6)
        assertEquals(58.0, anchor.verticalOffset.toDouble(), 1e-6)
    }

    @Test
    fun `行边界命中归属后一行`() {
        // 起点 10 恰为第一行右端点，按口径归第二行，不留在首行。
        val boundary = listOf(hit(10, 11, 0))
        val state = FindLocator.locate(layout, boundary)
        val anchor = located(state).anchor
        assertEquals(1, anchor.lineIndex)
        assertEquals(24.0, anchor.lineTop.toDouble(), 1e-6)
        assertEquals(0.0, anchor.ratioInLine.toDouble(), 1e-6)
    }

    @Test
    fun `行内比例偏移按字符折算`() {
        val middle = listOf(hit(15, 16, 0))
        val state = FindLocator.locate(layout, middle)
        val anchor = located(state).anchor
        assertEquals(1, anchor.lineIndex)
        assertEquals(0.5, anchor.ratioInLine.toDouble(), 1e-6)
        assertEquals(10.0, anchor.lineOffset.toDouble(), 1e-6)
        assertEquals(34.0, anchor.verticalOffset.toDouble(), 1e-6)
    }

    @Test
    fun `行内偏移夹取在零到行高范围内`() {
        val edges = listOf(hit(0, 1, 0), hit(9, 10, 1))
        val first = located(FindLocator.locateWithEvents(layout, edges, cursor = 0).state).anchor
        val last = located(FindLocator.locateWithEvents(layout, edges, cursor = 1).state).anchor
        assertTrue(first.lineOffset >= 0f && first.lineOffset <= 20f)
        assertTrue(last.lineOffset >= 0f && last.lineOffset <= 20f)
        assertEquals(0.0, first.lineOffset.toDouble(), 1e-6)
        assertEquals(18.0, last.lineOffset.toDouble(), 1e-6)
    }

    @Test
    fun `下一处推进到后续命中`() {
        val state = FindLocator.next(layout, hits, current = 0)
        val result = located(state)
        assertEquals(1, result.hitIndex)
        assertEquals(1, result.anchor.lineIndex)
    }

    @Test
    fun `上一处回退到前一命中`() {
        val state = FindLocator.prev(layout, hits, current = 2)
        val result = located(state)
        assertEquals(1, result.hitIndex)
        assertEquals(1, result.anchor.lineIndex)
    }

    @Test
    fun `末处再下一处环绕回首处`() {
        val state = FindLocator.next(layout, hits, current = 2)
        val wrapped = wrapped(state)
        assertEquals(0, wrapped.hitIndex)
        assertEquals(WrapDirection.FORWARD, wrapped.direction)
        assertEquals(0, wrapped.anchor.lineIndex)
    }

    @Test
    fun `首处再上一处环绕到末处`() {
        val state = FindLocator.prev(layout, hits, current = 0)
        val wrapped = wrapped(state)
        assertEquals(2, wrapped.hitIndex)
        assertEquals(WrapDirection.BACKWARD, wrapped.direction)
        assertEquals(2, wrapped.anchor.lineIndex)
    }

    @Test
    fun `单命中下一处环绕回到自身`() {
        val single = listOf(hit(2, 3, 0))
        val state = FindLocator.next(layout, single, current = 0)
        val wrapped = wrapped(state)
        assertEquals(0, wrapped.hitIndex)
        assertEquals(WrapDirection.FORWARD, wrapped.direction)
    }

    @Test
    fun `单命中上一处环绕回到自身`() {
        val single = listOf(hit(2, 3, 0))
        val state = FindLocator.prev(layout, single, current = 0)
        val wrapped = wrapped(state)
        assertEquals(0, wrapped.hitIndex)
        assertEquals(WrapDirection.BACKWARD, wrapped.direction)
    }

    @Test
    fun `零命中落空白态并带回行数`() {
        val state = FindLocator.locate(layout, emptyList())
        assertTrue(state is FindLocatorState.Blank)
        val blank = state as FindLocatorState.Blank
        assertEquals(3, blank.totalLines)
    }

    @Test
    fun `布局为空落拒绝`() {
        val emptyLayout = FindLayout(emptyList())
        val state = FindLocator.locate(emptyLayout, hits)
        val rejected = rejected(state)
        assertEquals(FindRejectReason.LAYOUT_EMPTY, rejected.reasonCode)
    }

    @Test
    fun `行高为零落拒绝`() {
        val badLayout = FindLayout(listOf(FindLine(0, 10, height = 0f, gap = 4f)))
        val state = FindLocator.locate(badLayout, listOf(hit(2, 3, 0)))
        assertEquals(FindRejectReason.LINE_HEIGHT_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `行高为负落拒绝`() {
        val badLayout = FindLayout(listOf(FindLine(0, 10, height = -5f, gap = 4f)))
        val state = FindLocator.locate(badLayout, listOf(hit(2, 3, 0)))
        assertEquals(FindRejectReason.LINE_HEIGHT_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `命中区间倒置落拒绝`() {
        val inverted = listOf(hit(8, 5, 0))
        val state = FindLocator.locate(layout, inverted)
        assertEquals(FindRejectReason.HIT_INTERVAL_INVERTED, rejected(state).reasonCode)
    }

    @Test
    fun `命中起点为负落越界拒绝`() {
        val negative = listOf(hit(-1, 2, 0))
        val state = FindLocator.locate(layout, negative)
        assertEquals(FindRejectReason.HIT_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `命中终点超总长落越界拒绝`() {
        val overflow = listOf(hit(28, 31, 0))
        val state = FindLocator.locate(layout, overflow)
        assertEquals(FindRejectReason.HIT_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `命中数超上限落拒绝`() {
        val tooMany = List(FindLocatorThresholds.MAX_HITS + 1) { hit(0, 1, it) }
        val state = FindLocator.locate(layout, tooMany)
        assertEquals(FindRejectReason.HIT_LIMIT_EXCEEDED, rejected(state).reasonCode)
    }

    @Test
    fun `游标序号越界落拒绝`() {
        val state = FindLocator.next(layout, hits, current = hits.size)
        assertEquals(FindRejectReason.HIT_OUT_OF_RANGE, rejected(state).reasonCode)
    }

    @Test
    fun `可视区外命中标记不在可视区`() {
        // 可视高 30：前两行行顶 0 / 24 在视内，末行行顶 48 在视外。
        val state = FindLocator.locateWithEvents(layout, hits, cursor = 2, viewportHeight = 30f).state
        val anchor = located(state).anchor
        assertFalse(anchor.inViewport)
        val first = located(FindLocator.locateWithEvents(layout, hits, cursor = 0, viewportHeight = 30f).state).anchor
        assertTrue(first.inViewport)
    }

    @Test
    fun `重复定位结果逐项相等幂等`() {
        val first = FindLocator.locateWithEvents(layout, hits, cursor = 1).state
        val second = FindLocator.locateWithEvents(layout, hits, cursor = 1).state
        assertEquals(first, second)
        val nextOnce = FindLocator.next(layout, hits, current = 0)
        val nextTwice = FindLocator.next(layout, hits, current = 0)
        assertEquals(nextOnce, nextTwice)
    }

    @Test
    fun `事件序列末条为锚点落定`() {
        val outcome = FindLocator.locateWithEvents(layout, hits, cursor = 1)
        val last = outcome.events.last()
        assertTrue(last is FindLocatorEvent.AnchorResolved)
        assertEquals(1, (last as FindLocatorEvent.AnchorResolved).hitIndex)
    }
}
