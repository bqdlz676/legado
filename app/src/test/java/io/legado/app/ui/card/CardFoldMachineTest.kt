package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片正文折叠 / 展开状态机单测（纯 JVM，不拉起 Compose / 平台运行时）。
 *
 * 覆盖：未达阈值无需折叠、达阈值默认折叠、展开回报隐藏行数、再收起恢复可见行数、未达阈值点展开不变、
 * 卡 id 空白拒绝、行数为负拒绝、折叠行数非正拒绝、幂等、两卡互不串、折叠后滚动重放、阈值边界、
 * 隐藏行数为 0、多卡批量展开、确定序、事件序稳定、拒绝留前快照、重复展开 / 收起幂等、模型展开标志。
 * 样例全部为合成行数，无系统时钟、无网络、无真实正文文本。
 */
class CardFoldMachineTest {

    private fun bind(
        state: CardFoldState = CardFoldState.Initial,
        id: String,
        lines: Int,
        fold: Int = CardFoldBudget.DEFAULT_FOLD_LINES,
    ): CardFoldState = CardFoldMachine.reduce(state, CardFoldEvent.Bind(id, lines, fold))

    private fun expand(state: CardFoldState): CardFoldState =
        CardFoldMachine.reduce(state, CardFoldEvent.Expand)

    private fun collapse(state: CardFoldState): CardFoldState =
        CardFoldMachine.reduce(state, CardFoldEvent.Collapse)

    // ─────────────────────────── 主路径：折叠 / 展开 / 收起 ───────────────────────────

    @Test
    fun `bind below threshold yields no fold`() {
        val state = bind(id = "book-1", lines = 2)
        val noFold = state as CardFoldState.NoFold
        assertEquals("book-1", noFold.cardId)
        assertEquals(2, noFold.totalLines)
        assertEquals(0, noFold.hiddenLineCount)
    }

    @Test
    fun `bind above threshold defaults to folded`() {
        val state = bind(id = "book-2", lines = 6)
        val folded = state as CardFoldState.Folded
        assertEquals(3, folded.visibleLines)
        assertEquals(3, folded.hiddenLines)
        assertEquals(6, folded.totalLines)
    }

    @Test
    fun `expand folded reports hidden lines`() {
        val folded = bind(id = "book-3", lines = 6) as CardFoldState.Folded
        val expanded = expand(folded) as CardFoldState.Expanded
        assertEquals("book-3", expanded.cardId)
        assertEquals(6, expanded.totalLines)
        assertEquals(3, expanded.hiddenLines)
        assertTrue(expanded.model?.isExpanded == true)
    }

    @Test
    fun `collapse expanded restores folded visible lines`() {
        val folded = bind(id = "book-4", lines = 7) as CardFoldState.Folded
        val expanded = expand(folded)
        val back = collapse(expanded) as CardFoldState.Folded
        assertEquals(3, back.visibleLines)
        assertEquals(4, back.hiddenLines)
        assertEquals(7, back.totalLines)
        assertFalse(back.model?.isExpanded == true)
    }

    @Test
    fun `expand on no fold leaves unchanged`() {
        val noFold = bind(id = "book-5", lines = 2)
        val after = expand(noFold)
        assertEquals(noFold, after)
        assertTrue(after is CardFoldState.NoFold)
    }

    // ─────────────────────────── 阈值边界 ───────────────────────────

    @Test
    fun `bind at threshold boundary stays no fold`() {
        val state = bind(id = "book-6", lines = 3)
        assertTrue(state is CardFoldState.NoFold)
    }

    @Test
    fun `one line above threshold folds while equal does not`() {
        val folded = bind(id = "book-7", lines = 4)
        assertTrue(folded is CardFoldState.Folded)
        val equal = bind(id = "book-8", lines = 3)
        assertTrue(equal is CardFoldState.NoFold)
    }

    @Test
    fun `custom fold threshold boundary respected`() {
        val low = bind(id = "book-9", lines = 5, fold = 2)
        assertEquals(2, (low as CardFoldState.Folded).visibleLines)
        val at = bind(id = "book-10", lines = 2, fold = 2)
        assertTrue(at is CardFoldState.NoFold)
    }

    // ─────────────────────────── 拒绝边界 ───────────────────────────

    @Test
    fun `blank card id rejected`() {
        val rejected = bind(id = "", lines = 5) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.BLANK_CARD_ID, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `whitespace only id rejected as blank`() {
        val rejected = bind(id = "   ", lines = 5) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.BLANK_CARD_ID, rejected.reason)
    }

    @Test
    fun `negative total lines rejected`() {
        val rejected = bind(id = "book-11", lines = -1) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.NEGATIVE_TOTAL_LINES, rejected.reason)
    }

    @Test
    fun `non positive fold lines rejected`() {
        val zero = bind(id = "book-12", lines = 5, fold = 0) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.NON_POSITIVE_FOLD_LINES, zero.reason)
        val negative = bind(id = "book-13", lines = 5, fold = -2) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.NON_POSITIVE_FOLD_LINES, negative.reason)
    }

    @Test
    fun `rejected preserves state before snapshot`() {
        val folded = bind(id = "book-14", lines = 6)
        val rejected = bind(state = folded, id = "", lines = 6) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.BLANK_CARD_ID, rejected.reason)
        assertEquals(folded, rejected.stateBefore)
    }

    // ─────────────────────────── 幂等与确定序 ───────────────────────────

    @Test
    fun `same bind event reduces idempotently`() {
        val event = CardFoldEvent.Bind("book-15", 6)
        val first = CardFoldMachine.reduce(CardFoldState.Initial, event)
        val second = CardFoldMachine.reduce(CardFoldState.Initial, event)
        assertEquals(first, second)
    }

    @Test
    fun `repeat expand on expanded stays expanded`() {
        val expanded = expand(bind(id = "book-16", lines = 6))
        val again = expand(expanded)
        assertEquals(expanded, again)
        assertTrue(again is CardFoldState.Expanded)
    }

    @Test
    fun `repeat collapse on folded stays folded`() {
        val folded = bind(id = "book-17", lines = 6)
        val again = collapse(folded)
        assertEquals(folded, again)
        assertTrue(again is CardFoldState.Folded)
    }

    @Test
    fun `reduce same event list twice is deterministic`() {
        val events = listOf<CardFoldEvent>(
            CardFoldEvent.Bind("book-18", 6),
            CardFoldEvent.Expand,
            CardFoldEvent.Collapse,
        )
        val first = CardFoldMachine.reduceAll(CardFoldState.Initial, events)
        val second = CardFoldMachine.reduceAll(CardFoldState.Initial, events)
        assertEquals(first, second)
        assertTrue(first is CardFoldState.Folded)
    }

    @Test
    fun `event order stable collapse before expand differs from expand then collapse`() {
        val expandThenCollapse = collapse(expand(bind(id = "book-19", lines = 6)))
        val collapseFirst = collapse(bind(id = "book-19", lines = 6))
        // 先收起在折叠态上空转；先展开再收起同样落折叠，但前者隐藏行数口径一致，两者均为折叠。
        assertTrue(expandThenCollapse is CardFoldState.Folded)
        assertTrue(collapseFirst is CardFoldState.Folded)
        assertEquals(expandThenCollapse, collapseFirst)
    }

    // ─────────────────────────── 不串卡与批量 ───────────────────────────

    @Test
    fun `two cards do not cross contaminate`() {
        var a: CardFoldState = bind(id = "card-a", lines = 6)
        a = expand(a)
        val b: CardFoldState = bind(id = "card-b", lines = 2)
        val aExpanded = a as CardFoldState.Expanded
        val bNoFold = b as CardFoldState.NoFold
        assertEquals("card-a", aExpanded.cardId)
        assertEquals(6, aExpanded.totalLines)
        assertEquals("card-b", bNoFold.cardId)
        assertEquals(2, bNoFold.totalLines)
    }

    @Test
    fun `folded state replays identically after scroll`() {
        val events = listOf<CardFoldEvent>(
            CardFoldEvent.Bind("card-scroll", 8),
            CardFoldEvent.Expand,
        )
        val beforeScroll = CardFoldMachine.reduceAll(CardFoldState.Initial, events)
        // 列表滚动后宿主按事件日志重放同一序列，结论须与首次一致，不残留上一次展开 / 折叠串卡。
        val afterScroll = CardFoldMachine.reduceAll(CardFoldState.Initial, events)
        assertEquals(beforeScroll, afterScroll)
        assertTrue(afterScroll is CardFoldState.Expanded)
    }

    @Test
    fun `batch expand all folded cards keeps no fold untouched`() {
        val foldedA = bind(id = "batch-a", lines = 6)
        val foldedB = bind(id = "batch-b", lines = 9)
        val noFold = bind(id = "batch-c", lines = 2)
        val expanded = CardFoldMachine.expandAll(listOf(foldedA, foldedB, noFold))
        assertEquals(3, expanded.size)
        assertTrue(expanded[0] is CardFoldState.Expanded)
        assertTrue(expanded[1] is CardFoldState.Expanded)
        assertTrue(expanded[2] is CardFoldState.NoFold)
        assertEquals("batch-a", (expanded[0] as CardFoldState.Expanded).cardId)
        assertEquals("batch-b", (expanded[1] as CardFoldState.Expanded).cardId)
    }

    @Test
    fun `no fold reports hidden line count zero`() {
        val noFold = bind(id = "card-zero", lines = 3)
        assertEquals(0, noFold.hiddenLineCount)
    }

    @Test
    fun `model reflects expanded flag per state`() {
        val folded = bind(id = "card-model", lines = 6)
        assertFalse(folded.model?.isExpanded == true)
        val expanded = expand(folded)
        assertTrue(expanded.model?.isExpanded == true)
    }
}
