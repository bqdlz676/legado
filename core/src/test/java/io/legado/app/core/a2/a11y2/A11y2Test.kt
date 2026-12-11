package io.legado.app.core.a2.a11y2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * a11y2 三件（FocusPlanner2 / FocusSpeech2 / A11yStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：空输入与全装饰三态收口；竖排行优先 / 横排列优先排序；
 * 装饰剔除；朗读文案带角色前缀、空文本兜底；越界下标夹取；分组按角色固定次序；
 * 原始下标可回查；统计三态计数对账。
 */
class A11y2Test {

    private fun element(
        id: String,
        col: Int = 0,
        row: Int = 0,
        text: String = "正文",
        kind: FocusKind2 = FocusKind2.PARAGRAPH,
        decorative: Boolean = false,
    ) = FocusElement2(id = id, kind = kind, col = col, row = row, text = text, decorative = decorative)

    /** 边界：未提供任何元素收口为空输入态。 */
    @Test
    fun emptyInputWhenNoElements() {
        val order = FocusPlanner2.plan(emptyList())
        assertTrue(order is FocusOrder2.EmptyInput)
    }

    /** 非法：元素都标装饰，收口为全装饰态，不吐空序。 */
    @Test
    fun allDecorativeWhenAllMarked() {
        val order = FocusPlanner2.plan(
            listOf(element("d1", decorative = true), element("d2", decorative = true)),
        )
        assertTrue(order is FocusOrder2.AllDecorative)
    }

    /** 正常：竖排按行优先、同行再按列排序。 */
    @Test
    fun verticalSortRowThenCol() {
        val order = FocusPlanner2.plan(
            listOf(
                element("a", col = 2, row = 1),
                element("b", col = 0, row = 0),
                element("c", col = 1, row = 1),
            ),
            axis = ReadingAxis2.VERTICAL,
        )
        val ready = order as FocusOrder2.Ready
        assertEquals(listOf("b", "a", "c"), ready.items.map { it.element.id })
    }

    /** 正常：横排按列优先、同列再按行排序。 */
    @Test
    fun horizontalSortColThenRow() {
        val order = FocusPlanner2.plan(
            listOf(
                element("a", col = 1, row = 2),
                element("b", col = 0, row = 1),
                element("c", col = 1, row = 0),
            ),
            axis = ReadingAxis2.HORIZONTAL,
        )
        val ready = order as FocusOrder2.Ready
        assertEquals(listOf("b", "c", "a"), ready.items.map { it.element.id })
    }

    /** 正常：朗读文案按类型带角色前缀。 */
    @Test
    fun speechPrefixByKind() {
        val heading = FocusSpeech2.compose(element("h", kind = FocusKind2.HEADING, text = "关雎"))
        val note = FocusSpeech2.compose(element("n", kind = FocusKind2.ANNOTATION, text = "笺云"))
        assertEquals("标题：关雎", heading)
        assertEquals("批注：笺云", note)
    }

    /** 边界：文本空白时给兜底占位，不吐空串。 */
    @Test
    fun blankTextGetsPlaceholder() {
        assertTrue(FocusSpeech2.compose(element("x", text = "   ")).endsWith("（无文本）"))
    }

    /** 正常：带序号文案把 0 基序号转成 1 基「第 N 项」。 */
    @Test
    fun speechWithOrdinalIsOneBased() {
        assertEquals("第 3 项 · 正文：关雎", FocusSpeech2.composeWithOrdinal(element("a", text = "关雎"), 2))
    }

    /** 边界：下标越过末项夹到末项。 */
    @Test
    fun clampIndexUpperBound() {
        val order = FocusOrder2.Ready(
            listOf(element("a"), element("b"), element("c")).mapIndexed { i, e -> FocusItem2(i, e, "") },
        )
        assertEquals(2, FocusPlanner2.clampIndex(order, 99)!!)
    }

    /** 边界：下标为负夹到首项。 */
    @Test
    fun clampIndexLowerBound() {
        val order = FocusOrder2.Ready(
            listOf(element("a"), element("b")).mapIndexed { i, e -> FocusItem2(i, e, "") },
        )
        assertEquals(0, FocusPlanner2.clampIndex(order, -5)!!)
    }

    /** 非法：非就绪态收口返 null，不抛异常。 */
    @Test
    fun clampIndexNullOnNonReady() {
        assertNull(FocusPlanner2.clampIndex(FocusOrder2.EmptyInput, 0))
        assertNull(FocusPlanner2.clampIndex(FocusOrder2.AllDecorative, 0))
    }

    /** 边界：夹取明细告知请求是否本就越界。 */
    @Test
    fun clampDetailReportsOutOfBounds() {
        val order = FocusOrder2.Ready(
            listOf(element("a"), element("b")).mapIndexed { i, e -> FocusItem2(i, e, "") },
        )
        assertTrue(FocusPlanner2.clampDetail(order, 9).wasOutOfBounds)
        assertFalse(FocusPlanner2.clampDetail(order, 0).wasOutOfBounds)
        assertEquals(1, FocusPlanner2.clampDetail(order, 9).index)
    }

    /** 正常：装饰元素不进朗读序。 */
    @Test
    fun decorativeExcludedFromOrder() {
        val order = FocusPlanner2.plan(
            listOf(element("real"), element("deco", decorative = true)),
        )
        assertEquals("real", (order as FocusOrder2.Ready).items.first().element.id)
    }

    /** 正常：originIndex 保留可读序列内原始下标，排序后仍可回查。 */
    @Test
    fun originIndexKeepsReadablePosition() {
        val order = FocusPlanner2.plan(
            listOf(element("late", col = 0, row = 5), element("early", col = 0, row = 0)),
        )
        val ready = order as FocusOrder2.Ready
        assertEquals(1, ready.items.first { it.element.id == "early" }.originIndex)
        assertEquals(0, ready.items.first { it.element.id == "late" }.originIndex)
    }

    /** 正常：分组按角色固定次序，空角色不出空组。 */
    @Test
    fun groupFollowsBroadcastOrder() {
        val groups = FocusSpeech2.group(
            listOf(
                element("p1", kind = FocusKind2.PARAGRAPH),
                element("h1", kind = FocusKind2.HEADING),
                element("a1", kind = FocusKind2.ANNOTATION),
            ),
            axis = ReadingAxis2.VERTICAL,
        )
        assertEquals(
            listOf(FocusKind2.HEADING, FocusKind2.PARAGRAPH, FocusKind2.ANNOTATION),
            groups.map { it.kind },
        )
    }

    /** 正常：Recorder 对三态与装饰数分别累计，快照对账一致。 */
    @Test
    fun recorderCountsThreeStatesAndDecorative() {
        val recorder = A11yStatsRecorder()
        recorder.record(FocusPlanner2.plan(listOf(element("a"), element("b"))))
        recorder.record(FocusPlanner2.plan(emptyList()))
        recorder.record(FocusPlanner2.plan(listOf(element("d", decorative = true))))
        recorder.recordDecorative(1)
        val stats = recorder.snapshot()
        assertEquals(2, stats.plannedCount)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.allDecorativeCount)
        assertEquals(1, stats.decorativeCount)
    }
}
