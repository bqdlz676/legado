package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleListNumberer] 气泡内有序列表项编号识别、分组与重排单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 覆盖：连续编号无需重排、跳号重排、重号重排、十进制 / 圈号 / 括号三形式各自识别、同段形式
 * 混用拒绝、零行拒绝、行数超上限拒绝、编号超上限拒绝、单行列表、两段列表分组、幂等、改写项数
 * 回报、中文圈号、全角括号数字、全角数字与句点、跨组异形式允许、大样本抽样、确定序不依赖 hash。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleListNumbererTest {

    /** 取无需重排态；非 AlreadyOrdered 直接判红，便于后续取分组清单断言。 */
    private fun ordered(state: BubbleListNumberState): BubbleListNumberState.AlreadyOrdered {
        assertTrue("应为无需重排态，实际 $state", state is BubbleListNumberState.AlreadyOrdered)
        return state as BubbleListNumberState.AlreadyOrdered
    }

    /** 取已重排态；非 Renumbered 直接判红，便于断言改写项数与新编号。 */
    private fun renumbered(state: BubbleListNumberState): BubbleListNumberState.Renumbered {
        assertTrue("应为已重排态，实际 $state", state is BubbleListNumberState.Renumbered)
        return state as BubbleListNumberState.Renumbered
    }

    /** 取拒绝态；非 Rejected 直接判红，便于断言原因码。 */
    private fun rejected(state: BubbleListNumberState): BubbleListNumberState.Rejected {
        assertTrue("应为拒绝态，实际 $state", state is BubbleListNumberState.Rejected)
        return state as BubbleListNumberState.Rejected
    }

    @Test
    fun `连续编号十进制 无需重排 原编号保留`() {
        val state = ordered(BubbleListNumberer.analyze(listOf("1. 甲", "2. 乙", "3. 丙")))
        assertEquals(1, state.groupCount)
        val items = state.groups.single().items
        assertEquals(3, items.size)
        items.forEachIndexed { index, item ->
            assertEquals(index + 1, item.originalNumber)
            assertEquals(index + 1, item.renumberedNumber)
            assertEquals(ListItemForm.DECIMAL, item.form)
        }
    }

    @Test
    fun `跳号 按出现顺序重排并回报改写项数`() {
        val state = renumbered(BubbleListNumberer.analyze(listOf("1. 甲", "3. 乙")))
        assertEquals(1, state.groupCount)
        assertEquals(1, state.rewrittenCount)
        val items = state.groups.single().items
        assertEquals(listOf(1, 2), items.map { it.renumberedNumber })
        assertEquals(listOf(1, 3), items.map { it.originalNumber })
    }

    @Test
    fun `重号 按出现顺序重排 后一项保留同号`() {
        val state = renumbered(BubbleListNumberer.analyze(listOf("2. 甲", "2. 乙")))
        assertEquals(1, state.rewrittenCount)
        val items = state.groups.single().items
        assertEquals(listOf(1, 2), items.map { it.renumberedNumber })
        assertEquals(listOf(2, 2), items.map { it.originalNumber })
    }

    @Test
    fun `十进制点号形式识别 原片段留痕`() {
        val group = ordered(BubbleListNumberer.analyze(listOf("1. 甲"))).groups.single()
        val item = group.items.single()
        assertEquals(ListItemForm.DECIMAL, item.form)
        assertEquals("1.", item.raw)
        assertEquals("甲", item.body)
    }

    @Test
    fun `中文圈号形式识别 归一编号`() {
        val group = ordered(BubbleListNumberer.analyze(listOf("① 甲"))).groups.single()
        val item = group.items.single()
        assertEquals(ListItemForm.CIRCLED, item.form)
        assertEquals(1, item.originalNumber)
        assertEquals("①", item.raw)
    }

    @Test
    fun `括号数字形式识别 半角括号`() {
        val group = ordered(BubbleListNumberer.analyze(listOf("(1) 甲"))).groups.single()
        val item = group.items.single()
        assertEquals(ListItemForm.PAREN, item.form)
        assertEquals("(1)", item.raw)
        assertEquals("甲", item.body)
    }

    @Test
    fun `同段形式混用 拒绝 MIXED_FORM`() {
        val r = rejected(BubbleListNumberer.analyze(listOf("1. 甲", "② 乙")))
        assertEquals(ListNumberRejectReason.MIXED_FORM, r.reason)
        assertEquals(2, r.rowCount)
    }

    @Test
    fun `零行清单 拒绝 EMPTY_ROWS`() {
        val r = rejected(BubbleListNumberer.analyze(emptyList()))
        assertEquals(ListNumberRejectReason.EMPTY_ROWS, r.reason)
        assertEquals(0, r.rowCount)
    }

    @Test
    fun `行数超上限 拒绝 TOO_MANY_ROWS`() {
        val lines = List(ListNumberBudget.MAX_ROWS + 1) { "$it. 词条" }
        val r = rejected(BubbleListNumberer.analyze(lines))
        assertEquals(ListNumberRejectReason.TOO_MANY_ROWS, r.reason)
        assertEquals(ListNumberBudget.MAX_ROWS + 1, r.rowCount)
    }

    @Test
    fun `编号超上限 拒绝 NUMBER_TOO_LARGE`() {
        val lines = listOf("${ListNumberBudget.MAX_NUMBER + 1}. 词条")
        val r = rejected(BubbleListNumberer.analyze(lines))
        assertEquals(ListNumberRejectReason.NUMBER_TOO_LARGE, r.reason)
        // rowCount 口径为输入清单实际行数（见 Rejected 状态 KDoc）；越限编号体现在 reason，不进本行数字段。
        assertEquals(1, r.rowCount)
    }

    @Test
    fun `单行列表 归一组 正文留痕`() {
        val state = ordered(BubbleListNumberer.analyze(listOf("1. 独条")))
        assertEquals(1, state.groupCount)
        assertEquals(1, state.groups.single().items.size)
        assertEquals("独条", state.groups.single().items.single().body)
    }

    @Test
    fun `两段列表 无编号行断开分组`() {
        val state = ordered(
            BubbleListNumberer.analyze(listOf("1. 甲", "中间一句无编号", "1. 乙")),
        )
        assertEquals(2, state.groupCount)
        assertEquals(1, state.groups[0].items.single().originalNumber)
        assertEquals(1, state.groups[1].items.single().originalNumber)
    }

    @Test
    fun `幂等 同输入两次结论逐字段一致`() {
        val lines = listOf("3. 甲", "1. 乙", "2. 丙")
        assertEquals(BubbleListNumberer.analyze(lines), BubbleListNumberer.analyze(lines))
    }

    @Test
    fun `乱序三项 改写项数全报 新编号连续`() {
        val state = renumbered(BubbleListNumberer.analyze(listOf("3. 甲", "4. 乙", "5. 丙")))
        assertEquals(3, state.rewrittenCount)
        val items = state.groups.single().items
        assertEquals(listOf(1, 2, 3), items.map { it.renumberedNumber })
    }

    @Test
    fun `中文圈号连续序列 无需重排`() {
        val state = ordered(BubbleListNumberer.analyze(listOf("① 甲", "② 乙", "③ 丙")))
        val items = state.groups.single().items
        assertEquals(ListItemForm.CIRCLED, state.groups.single().form)
        assertEquals(listOf(1, 2, 3), items.map { it.originalNumber })
    }

    @Test
    fun `全角括号数字形式识别 归一编号`() {
        val state = ordered(BubbleListNumberer.analyze(listOf("（1） 甲", "（2） 乙")))
        val items = state.groups.single().items
        assertEquals(ListItemForm.PAREN, state.groups.single().form)
        assertEquals("（1）", items[0].raw)
        assertEquals("（2）", items[1].raw)
    }

    @Test
    fun `全角数字与全角句点 识别为十进制`() {
        val group = ordered(BubbleListNumberer.analyze(listOf("１． 甲"))).groups.single()
        val item = group.items.single()
        assertEquals(ListItemForm.DECIMAL, item.form)
        assertEquals(1, item.originalNumber)
    }

    @Test
    fun `跨组形式不同 各自归组允许`() {
        val state = ordered(BubbleListNumberer.analyze(listOf("1. 甲", "断开", "① 乙")))
        assertEquals(2, state.groupCount)
        assertEquals(ListItemForm.DECIMAL, state.groups[0].form)
        assertEquals(ListItemForm.CIRCLED, state.groups[1].form)
    }

    @Test
    fun `大样本二十项逆序 重排为连续 1 到 20`() {
        val lines = (20 downTo 1).map { "$it. 词$it" }
        val state = renumbered(BubbleListNumberer.analyze(lines))
        val items = state.groups.single().items
        assertEquals(20, items.size)
        assertEquals((1..20).toList(), items.map { it.renumberedNumber })
        assertEquals((20 downTo 1).toList(), items.map { it.originalNumber })
        assertEquals(20, state.rewrittenCount)
    }

    @Test
    fun `确定序 分组与条目按行序号升序 不依赖 hash`() {
        val state = renumbered(
            BubbleListNumberer.analyze(listOf("2. 甲", "断开段", "1. 乙", "断开段", "3. 丙")),
        )
        assertEquals(3, state.groupCount)
        val rowIndexes = state.groups.flatMap { group -> group.items.map { it.rowIndex } }
        assertEquals(rowIndexes, rowIndexes.sorted())
        val groupIndexes = state.groups.map { it.groupIndex }
        assertEquals(groupIndexes, groupIndexes.sorted())
    }
}
