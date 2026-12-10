package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB216 · 卡片折叠 / 展开决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径。与既有
 * [CardFoldMachineTest] 的分工：既有件推演折叠 / 展开 / 收起主路径、阈值边界与两卡不串；
 * 本件只钉 reduceAll 空序列边界、拒绝态无前快照回退、拒绝态后续事件回退前快照再流转、
 * 校验原因优先级、批量展开确定序与默认阈值常量现值，逐条回源
 * app/src/main/java/io/legado/app/ui/card/CardFoldMachine.kt 与 CardFoldState.kt 行号。
 */
class CardPinFoldContractTest {

    private fun bind(
        state: CardFoldState = CardFoldState.Initial,
        id: String,
        lines: Int,
        fold: Int = CardFoldBudget.DEFAULT_FOLD_LINES,
    ): CardFoldState = CardFoldMachine.reduce(state, CardFoldEvent.Bind(id, lines, fold))

    private fun reject(
        reason: CardFoldRejectReason,
        detail: String,
        before: CardFoldState?,
    ): CardFoldState.Rejected = CardFoldState.Rejected(
        reason = reason,
        detail = detail,
        stateBefore = before,
    )

    // ---------- 空序列与常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `reduceAll empty event list returns initial unchanged`() {
        // 被 pin：CardFoldMachine.kt:27-33 顺序归约；空序列原样返回 initial（L28 current=initial，L29-32 循环不执行）
        val events: List<CardFoldEvent> = emptyList()
        val result = CardFoldMachine.reduceAll(CardFoldState.Initial, events)
        assertEquals(CardFoldState.Initial, result)
    }

    @Test
    fun `default fold budget constant pinned at three lines`() {
        // 被 pin：CardFoldState.kt:25 DEFAULT_FOLD_LINES = 3（兜底：对齐气泡「2~3 行解释」上限，沿用既有实现，不新增口径）
        assertEquals(3, CardFoldBudget.DEFAULT_FOLD_LINES)
        // 被 pin：CardFoldState.kt:144-148 Initial 装配默认 foldLines 快照
        val initial = CardFoldState.Initial as CardFoldState.NoFold
        assertEquals(CardFoldBudget.DEFAULT_FOLD_LINES, initial.foldLines)
        assertEquals("", initial.cardId)
        assertEquals(0, initial.totalLines)
    }

    // ---------- 拒绝态无前快照回退 ----------

    @Test
    fun `rejected without before snapshot exposes null model and zero hidden lines`() {
        // 被 pin：CardFoldState.kt:126 Rejected.model = stateBefore?.model（无前快照为 null）
        // 被 pin：CardFoldState.kt:138 Rejected.hiddenLineCount = stateBefore?.hiddenLineCount ?: 0
        val rejected = reject(CardFoldRejectReason.BLANK_CARD_ID, "无前快照拒绝", before = null)
        assertNull(rejected.model)
        assertEquals(0, rejected.hiddenLineCount)
    }

    // ---------- 拒绝态后续事件：回退前快照再流转 ----------

    @Test
    fun `expand from rejected unwraps folded snapshot then transitions to expanded`() {
        // 被 pin：CardFoldMachine.kt:125-126 unwrap 拒绝态回退 stateBefore
        // 被 pin：CardFoldMachine.kt:62-68 回退后 base 为 Folded 时转 Expanded 并保留 hiddenLines
        val folded = bind(id = "pin-fold-1", lines = 7) as CardFoldState.Folded
        val rejected = reject(CardFoldRejectReason.BLANK_CARD_ID, "绑定被拒", before = folded)
        val after = CardFoldMachine.reduce(rejected, CardFoldEvent.Expand)
        val expanded = after as CardFoldState.Expanded
        assertEquals("pin-fold-1", expanded.cardId)
        assertEquals(7, expanded.totalLines)
        assertEquals(4, expanded.hiddenLines)
        assertEquals(3, expanded.foldLines)
    }

    @Test
    fun `collapse from rejected unwraps expanded snapshot back to folded`() {
        // 被 pin：CardFoldMachine.kt:125-126 unwrap 拒绝态回退 stateBefore
        // 被 pin：CardFoldMachine.kt:77-84 回退后 base 为 Expanded 时回原可见行数 Folded
        val expanded = CardFoldState.Expanded(
            cardId = "pin-fold-2",
            totalLines = 7,
            hiddenLines = 4,
            foldLines = 3,
        )
        val rejected = reject(CardFoldRejectReason.NEGATIVE_TOTAL_LINES, "绑定被拒", before = expanded)
        val after = CardFoldMachine.reduce(rejected, CardFoldEvent.Collapse)
        val back = after as CardFoldState.Folded
        assertEquals("pin-fold-2", back.cardId)
        assertEquals(7, back.totalLines)
        assertEquals(3, back.visibleLines)
        assertEquals(4, back.hiddenLines)
    }

    @Test
    fun `expand on rejected without before snapshot stays rejected`() {
        // 被 pin：CardFoldMachine.kt:71 onExpand 兜底 else -> state；无前快照时 unwrap 回自身（CardFoldMachine.kt:126）
        val rejected = reject(CardFoldRejectReason.NON_POSITIVE_FOLD_LINES, "无前快照拒绝", before = null)
        val after = CardFoldMachine.reduce(rejected, CardFoldEvent.Expand)
        assertEquals(rejected, after)
        assertTrue(after is CardFoldState.Rejected)
    }

    // ---------- 校验原因优先级 ----------

    @Test
    fun `blank card id outranks negative total and non positive fold lines`() {
        // 被 pin：CardFoldMachine.kt:100-106 先判卡 id 空白；命中即返回，不再走 L107 总行数闸与 L114 折叠行闸
        val rejected = bind(id = "   ", lines = -5, fold = -1) as CardFoldState.Rejected
        assertEquals(CardFoldRejectReason.BLANK_CARD_ID, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    // ---------- 批量展开确定序 ----------

    @Test
    fun `expandAll preserves input order across mixed states`() {
        // 被 pin：CardFoldMachine.kt:36-37 expandAll 按输入列表 map 逐卡 Expand，输出顺序与输入一致，不依赖 Map 遍历序
        val foldedA = bind(id = "pin-a", lines = 6)
        val expandedB = CardFoldMachine.reduce(bind(id = "pin-b", lines = 8), CardFoldEvent.Expand)
        val noFoldC = bind(id = "pin-c", lines = 2)
        val expanded = CardFoldMachine.expandAll(listOf(foldedA, expandedB, noFoldC))
        assertEquals(3, expanded.size)
        assertEquals("pin-a", (expanded[0] as CardFoldState.Expanded).cardId)
        assertEquals("pin-b", (expanded[1] as CardFoldState.Expanded).cardId)
        assertTrue(expanded[2] is CardFoldState.NoFold)
        assertEquals("pin-c", (expanded[2] as CardFoldState.NoFold).cardId)
    }
}
