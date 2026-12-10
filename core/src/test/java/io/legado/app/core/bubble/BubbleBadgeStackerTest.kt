package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleBadgeStacker] 角标堆叠 / 优先级 / 超量合并单测（纯 JVM，只用 org.junit，
 * 不引 Android / androidx / ui 类型）。
 *
 * 覆盖：优先级降序、同来源合并计数、可见上限合并总括、零计数不显示、负计数拒绝、
 * 同优先级字典序稳定序、硬上限截断、清除单条、全清、幂等、空集、单条、重复堆叠一致、
 * 合并文本口径、空来源码拒绝、缺席剔除幂等、零计数夹杂保留、合并数可核、上限内无总括、
 * 总括条剔除重算。每条用例标注「改坏哪条规则会让它红」；断言均为可失败断言，禁空转。
 */
class BubbleBadgeStackerTest {

    // ---- 助手：按 sealed 分支取型，取型失败即红，不拿 null 兜底 ----

    private fun asStacked(state: BubbleBadgeState): BubbleBadgeState.Stacked {
        assertTrue("应落 Stacked，实得 $state", state is BubbleBadgeState.Stacked)
        return state as BubbleBadgeState.Stacked
    }

    private fun asMerged(state: BubbleBadgeState): BubbleBadgeState.Merged {
        assertTrue("应落 Merged，实得 $state", state is BubbleBadgeState.Merged)
        return state as BubbleBadgeState.Merged
    }

    private fun asCapped(state: BubbleBadgeState): BubbleBadgeState.Capped {
        assertTrue("应落 Capped，实得 $state", state is BubbleBadgeState.Capped)
        return state as BubbleBadgeState.Capped
    }

    private fun asRejected(state: BubbleBadgeState): BubbleBadgeState.Rejected {
        assertTrue("应落 Rejected，实得 $state", state is BubbleBadgeState.Rejected)
        return state as BubbleBadgeState.Rejected
    }

    /** 构造一条原始角标；text 缺省取显示名。 */
    private fun badge(
        code: String,
        label: String,
        priority: Int,
        count: Int,
        text: String = label,
    ): BubbleBadge = BubbleBadge(
        sourceCode = code,
        sourceLabel = label,
        priority = priority,
        count = count,
        text = text,
    )

    // ---- 排序与合并 ----

    /** 优先级降序：高优先级先上屏（改坏排序方向会把低优先级排到前面）。 */
    @Test
    fun priorityDescending_higherPriorityFirst() {
        val raw = listOf(
            badge("a", "字典", 10, 1),
            badge("b", "人物库", 30, 1),
            badge("c", "地名库", 20, 1),
        )
        val state = asStacked(BubbleBadgeStacker.stack(raw))
        assertEquals(listOf("b", "c", "a"), state.visible.map { it.sourceCode })
    }

    /** 同来源合并计数：同码计数求和，显示名按「名 +N」口径，合并数可核。 */
    @Test
    fun sameSource_countsAreMerged() {
        val raw = listOf(
            badge("dict", "字典", 5, 2),
            badge("dict", "字典", 5, 3),
        )
        val state = asStacked(BubbleBadgeStacker.stack(raw))
        assertEquals(1, state.visible.size)
        assertEquals(5, state.visible.first().count)
        assertEquals(1, state.sourceMergedCount)
        assertEquals("字典 +5", state.visible.first().displayText)
    }

    /** 同优先级稳定序：并列时按来源码字典序升序，与输入先后无关。 */
    @Test
    fun samePriority_stableBySourceCodeLexicographic() {
        val raw = listOf(
            badge("b", "乙", 20, 1),
            badge("a", "甲", 20, 1),
            badge("c", "丙", 20, 1),
        )
        val state = asStacked(BubbleBadgeStacker.stack(raw))
        assertEquals(listOf("a", "b", "c"), state.visible.map { it.sourceCode })
    }

    // ---- 可见上限与总括 ----

    /** 超可见上限：前 3 条上屏，其余合成一条总括，写明被合并数。 */
    @Test
    fun overVisibleLimit_foldsSummary() {
        val raw = listOf(
            badge("a", "甲", 40, 1),
            badge("b", "乙", 30, 1),
            badge("c", "丙", 20, 1),
            badge("d", "丁", 10, 1),
        )
        val state = asMerged(BubbleBadgeStacker.stack(raw))
        assertEquals(3, state.visible.size)
        assertEquals(1, state.mergedCount)
        assertEquals("其余 +1", state.summary.displayText)
        assertEquals(BubbleBadgeBudget.SUMMARY_SOURCE_CODE, state.summary.sourceCode)
    }

    /** 合并文本口径：折叠 2 组时总括文案为「其余 +2」，总括计数为折叠组命中计数之和。 */
    @Test
    fun mergedText_format_andSummaryCountIsSum() {
        val raw = listOf(
            badge("a", "甲", 50, 1),
            badge("b", "乙", 40, 1),
            badge("c", "丙", 30, 1),
            badge("d", "丁", 20, 2),
            badge("e", "戊", 10, 3),
        )
        val state = asMerged(BubbleBadgeStacker.stack(raw))
        assertEquals(2, state.mergedCount)
        assertEquals("其余 +2", state.summary.displayText)
        assertEquals(5, state.summary.count)
    }

    /** 上限内不产生总括条：3 条落 Stacked，同来源合并数为 0。 */
    @Test
    fun withinLimit_hasNoSummary() {
        val raw = listOf(
            badge("a", "甲", 30, 1),
            badge("b", "乙", 20, 1),
            badge("c", "丙", 10, 1),
        )
        val state = asStacked(BubbleBadgeStacker.stack(raw))
        assertEquals(3, state.visible.size)
        assertEquals(0, state.sourceMergedCount)
    }

    // ---- 零计数与拒绝 ----

    /** 零计数不上屏：单条零计数落无角标态。 */
    @Test
    fun zeroCount_notDisplayed() {
        val state = BubbleBadgeStacker.stack(listOf(badge("x", "X", 1, 0)))
        assertTrue("零计数应落 Empty", state is BubbleBadgeState.Empty)
    }

    /** 零计数夹杂：其余有效条目保留，零计数条目被过滤。 */
    @Test
    fun zeroCountAmongValid_droppedButOthersKept() {
        val raw = listOf(
            badge("a", "甲", 30, 0),
            badge("b", "乙", 20, 1),
            badge("c", "丙", 10, 1),
        )
        val state = asStacked(BubbleBadgeStacker.stack(raw))
        assertEquals(listOf("b", "c"), state.visible.map { it.sourceCode })
    }

    /** 负计数拒绝：落 Rejected 并带 NEGATIVE_COUNT 原因码。 */
    @Test
    fun negativeCount_rejected() {
        val raw = listOf(badge("a", "甲", 30, -1))
        val state = asRejected(BubbleBadgeStacker.stack(raw))
        assertEquals(BadgeRejectReason.NEGATIVE_COUNT, state.reason)
        assertEquals("a", state.offendingCode)
    }

    /** 空来源码拒绝：落 Rejected 并带 BLANK_SOURCE_CODE 原因码。 */
    @Test
    fun blankSourceCode_rejected() {
        val raw = listOf(badge("   ", "无名", 30, 1))
        val state = asRejected(BubbleBadgeStacker.stack(raw))
        assertEquals(BadgeRejectReason.BLANK_SOURCE_CODE, state.reason)
    }

    // ---- 硬上限截断 ----

    /** 超硬截断线：尾部丢弃并标 capped，丢弃数可核。 */
    @Test
    fun overHardLimit_cappedAndDropsTail() {
        val raw = (1..13).map { n ->
            badge("g%02d".format(n), "组$n", priority = n, count = 1)
        }
        val state = asCapped(BubbleBadgeStacker.stack(raw))
        assertTrue(state.capped)
        assertEquals(1, state.droppedCount)
        assertEquals(4, state.visible.size)
        assertEquals(BubbleBadgeBudget.SUMMARY_SOURCE_CODE, state.visible.last().sourceCode)
    }

    // ---- 清除与全清 ----

    /** 清除单条：按来源码剔除后重算，剩余条目保留。 */
    @Test
    fun dismissSource_removesSingle() {
        val raw = listOf(
            badge("a", "甲", 30, 1),
            badge("b", "乙", 20, 1),
            badge("c", "丙", 10, 1),
        )
        val stacked = asStacked(BubbleBadgeStacker.stack(raw))
        val after = asStacked(BubbleBadgeStacker.dismiss(stacked, "b"))
        assertEquals(listOf("a", "c"), after.visible.map { it.sourceCode })
    }

    /** 剔除缺席来源码：状态原样返回（幂等）。 */
    @Test
    fun dismiss_absentSource_isIdempotent() {
        val raw = listOf(badge("a", "甲", 30, 1))
        val stacked = BubbleBadgeStacker.stack(raw)
        val after = BubbleBadgeStacker.dismiss(stacked, "nope")
        assertEquals(stacked, after)
    }

    /** 总括条剔除：从 Merged 剔除总括码后按可见条目重算为 Stacked。 */
    @Test
    fun dismiss_summaryCode_rebuildsFromVisible() {
        val raw = listOf(
            badge("a", "甲", 40, 1),
            badge("b", "乙", 30, 1),
            badge("c", "丙", 20, 1),
            badge("d", "丁", 10, 1),
        )
        val merged = asMerged(BubbleBadgeStacker.stack(raw))
        val after = asStacked(
            BubbleBadgeStacker.dismiss(merged, BubbleBadgeBudget.SUMMARY_SOURCE_CODE),
        )
        assertEquals(3, after.visible.size)
    }

    /** 全清：任意态（含 Merged）回到 Empty。 */
    @Test
    fun clearAll_returnsEmpty() {
        val raw = listOf(
            badge("a", "甲", 40, 1),
            badge("b", "乙", 30, 1),
            badge("c", "丙", 20, 1),
            badge("d", "丁", 10, 1),
        )
        val merged = BubbleBadgeStacker.stack(raw)
        assertTrue(BubbleBadgeStacker.clearAll(merged) is BubbleBadgeState.Empty)
    }

    /** 全清对拒绝态同样复位到 Empty。 */
    @Test
    fun clearAll_onRejected_returnsEmpty() {
        val rejected = BubbleBadgeStacker.stack(listOf(badge("a", "甲", 30, -2)))
        assertTrue(BubbleBadgeStacker.clearAll(rejected) is BubbleBadgeState.Empty)
    }

    // ---- 幂等与确定性 ----

    /** 同输入重复堆叠：两次结论逐项相等（幂等）。 */
    @Test
    fun stack_sameInput_isIdempotent() {
        val raw = listOf(
            badge("a", "甲", 30, 2),
            badge("b", "乙", 20, 1),
            badge("c", "丙", 10, 4),
        )
        assertEquals(BubbleBadgeStacker.stack(raw), BubbleBadgeStacker.stack(raw))
    }

    /** 重复堆叠同一集合：输入乱序后结论一致（确定性）。 */
    @Test
    fun repeatedStack_shuffledInput_consistent() {
        val raw = listOf(
            badge("a", "甲", 30, 1),
            badge("b", "乙", 20, 1),
            badge("c", "丙", 10, 1),
            badge("d", "丁", 20, 2),
        )
        val shuffled = listOf(raw[3], raw[0], raw[2], raw[1])
        assertEquals(BubbleBadgeStacker.stack(raw), BubbleBadgeStacker.stack(shuffled))
    }

    /** 空集：落 Empty，不补占位条目。 */
    @Test
    fun emptyInput_returnsEmpty() {
        assertTrue(BubbleBadgeStacker.stack(emptyList()) is BubbleBadgeState.Empty)
    }

    /** 单条：落 Stacked，计数原样保留。 */
    @Test
    fun singleBadge_returnsStacked() {
        val state = asStacked(BubbleBadgeStacker.stack(listOf(badge("a", "甲", 30, 1))))
        assertEquals(1, state.visible.size)
        assertEquals(1, state.visible.first().count)
        assertFalse(state.visible.first().displayText.contains("+"))
    }

    /** 合并数可核：总括折叠组数与可见条目计数逐项对账。 */
    @Test
    fun mergedCount_isVerifiable() {
        val raw = listOf(
            badge("a", "甲", 50, 3),
            badge("b", "乙", 40, 1),
            badge("c", "丙", 30, 1),
            badge("d", "丁", 20, 2),
            badge("e", "戊", 10, 2),
        )
        val state = asMerged(BubbleBadgeStacker.stack(raw))
        assertEquals(2, state.mergedCount)
        assertEquals(3, state.visible.first().count)
        assertEquals(4, state.summary.count)
    }
}
