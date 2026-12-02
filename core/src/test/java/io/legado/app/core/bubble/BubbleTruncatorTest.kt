package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleTruncator] 截断 / 展开状态机单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：短文本不截断、句读边界截断、无边界硬切、行数 / 字数阈值先触发、展开还原、重复展开幂等、
 * 空串 / 纯空白 / 超长拒绝、全角标点边界、省略号落点、换行边界、非法预算兜底、收回快照、不可展开态。
 * 每条用例标注「改坏哪条规则会让它红」；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class BubbleTruncatorTest {

    // ---- 助手：按 sealed 分支取型，取型失败即红，不拿 null 兜底 ----

    private fun asIntact(state: BubbleTruncationState): BubbleTruncationState.Intact {
        assertTrue("应落 Intact，实得 $state", state is BubbleTruncationState.Intact)
        return state as BubbleTruncationState.Intact
    }

    private fun asTruncated(state: BubbleTruncationState): BubbleTruncationState.Truncated {
        assertTrue("应落 Truncated，实得 $state", state is BubbleTruncationState.Truncated)
        return state as BubbleTruncationState.Truncated
    }

    private fun asExpanded(state: BubbleTruncationState): BubbleTruncationState.Expanded {
        assertTrue("应落 Expanded，实得 $state", state is BubbleTruncationState.Expanded)
        return state as BubbleTruncationState.Expanded
    }

    private fun asRejected(state: BubbleTruncationState): BubbleTruncationState.Rejected {
        assertTrue("应落 Rejected，实得 $state", state is BubbleTruncationState.Rejected)
        return state as BubbleTruncationState.Rejected
    }

    private fun asFailed(state: BubbleTruncationState): BubbleTruncationState.Failed {
        assertTrue("应落 Failed，实得 $state", state is BubbleTruncationState.Failed)
        return state as BubbleTruncationState.Failed
    }

    // ---- 完整态 ----

    /** 短文本在双阈值内：应落 Intact，原文逐字保留（改坏完整判定会误截断）。 */
    @Test
    fun shortText_withinBudget_returnsIntact() {
        val state = BubbleTruncator.truncate("晋，诸侯国也。")
        val intact = asIntact(state)
        assertEquals("晋，诸侯国也。", intact.fullText)
    }

    /** 多句短文本仍在预算内：两句都保留，不落截断态。 */
    @Test
    fun multiSentence_withinBudget_returnsIntact() {
        val state = BubbleTruncator.truncate("郑庄公即位。克段于鄢。")
        val intact = asIntact(state)
        assertEquals("郑庄公即位。克段于鄢。", intact.fullText)
    }

    // ---- 截断边界 ----

    /** 句读边界：预算内最后一个句号后收口，保留段以句号结尾，非硬切。 */
    @Test
    fun sentenceEnd_boundary_truncatedAfterEnder() {
        val state = BubbleTruncator.truncate(
            text = "春秋初期，晋为大国。其后称霸中原。",
            charBudget = 10,
            lineBudget = 3,
        )
        val cut = asTruncated(state)
        assertEquals("春秋初期，晋为大国。", cut.retainedText)
        assertEquals(BoundaryKind.SENTENCE_END, cut.boundary)
        assertFalse("句读边界不得标硬切", cut.hardCut)
        assertEquals(TriggerKind.CHAR_BUDGET, cut.trigger)
    }

    /** 全角句读标点（。！？；）均可作收口边界，保留段落在标点之后。 */
    @Test
    fun fullWidthPunctuation_eachEndsAtBoundary() {
        val enders = listOf('。', '！', '？', '；')
        for (ender in enders) {
            val state = BubbleTruncator.truncate(
                text = "甲乙丙${ender}戊己庚辛",
                charBudget = 6,
                lineBudget = 3,
            )
            val cut = asTruncated(state)
            assertEquals("标点 $ender 应收口在句读边界", BoundaryKind.SENTENCE_END, cut.boundary)
            assertTrue("保留段应以 $ender 结尾", cut.retainedText.endsWith(ender.toString()))
            assertFalse("标点边界不得标硬切", cut.hardCut)
        }
    }

    /** 无句读也无换行：退硬位置切到字数预算，标 hardCut 与 HARD 边界。 */
    @Test
    fun noBoundary_fallsBackToHardCut() {
        val state = BubbleTruncator.truncate(
            text = "春秋战国诸侯争霸天下连年不息兵戈不断",
            charBudget = 10,
            lineBudget = 3,
        )
        val cut = asTruncated(state)
        assertEquals(10, cut.retainedText.length)
        assertEquals(BoundaryKind.HARD, cut.boundary)
        assertTrue("找不到语义边界必须标硬切", cut.hardCut)
    }

    /** 换行边界：行数超限时在换行符前收口，保留段不含换行符。 */
    @Test
    fun lineBreak_boundary_truncatedBeforeNewline() {
        val state = BubbleTruncator.truncate(
            text = "第一行内容\n第二行内容\n第三行内容\n第四行内容",
            charBudget = 200,
            lineBudget = 2,
        )
        val cut = asTruncated(state)
        assertEquals("第一行内容", cut.retainedText)
        assertEquals(BoundaryKind.LINE_BREAK, cut.boundary)
        assertFalse("换行边界不得标硬切", cut.hardCut)
        assertFalse("保留段不得残留换行符", cut.retainedText.contains('\n'))
    }

    // ---- 阈值触发档 ----

    /** 行数阈值先触发：短行堆叠、字数预算宽裕，触发档记 LINE_BUDGET。 */
    @Test
    fun manyShortLines_lineBudgetTriggersFirst() {
        val state = BubbleTruncator.truncate(
            text = "甲\n乙\n丙\n丁",
            charBudget = 100,
            lineBudget = 2,
        )
        val cut = asTruncated(state)
        assertEquals(TriggerKind.LINE_BUDGET, cut.trigger)
        assertEquals("甲", cut.retainedText)
    }

    /** 字数阈值先触发：单行长文、行数未超，触发档记 CHAR_BUDGET。 */
    @Test
    fun longSingleLine_charBudgetTriggersFirst() {
        val state = BubbleTruncator.truncate(
            text = "一二三四五六七八九十十一十二",
            charBudget = 8,
            lineBudget = 3,
        )
        val cut = asTruncated(state)
        assertEquals(TriggerKind.CHAR_BUDGET, cut.trigger)
        assertEquals(8, cut.retainedText.length)
    }

    // ---- 截断快照字段 ----

    /** 保留字数恒等于保留段长度；省略号落点与截断偏移一致且不越出原文。 */
    @Test
    fun keptCharsAndEllipsisPosition_matchRetainedSegment() {
        val state = BubbleTruncator.truncate(
            text = "春秋初期，晋为大国。其后称霸中原。",
            charBudget = 10,
            lineBudget = 3,
        )
        val cut = asTruncated(state)
        assertEquals(cut.retainedText.length, cut.keptChars)
        assertEquals(cut.retainedText.length, cut.ellipsisAt)
        assertEquals(cut.retainedText.length, cut.cutOffset)
        assertTrue("截断偏移不得越出原文", cut.cutOffset <= cut.originalText.length)
    }

    // ---- 展开 / 收回 ----

    /** 展开回到完整原文，且原截断快照随展开态保留，供收回。 */
    @Test
    fun expand_restoresOriginalTextAndKeepsSnapshot() {
        val truncated = asTruncated(
            BubbleTruncator.truncate(
                text = "春秋初期，晋为大国。其后称霸中原。",
                charBudget = 10,
                lineBudget = 3,
            ),
        )
        val expanded = asExpanded(BubbleTruncator.expand(truncated))
        assertEquals(truncated.originalText, expanded.fullText)
        assertEquals(truncated, expanded.snapshot)
    }

    /** 重复展开幂等：二次展开回到同一展开态与同一快照，不重复包装。 */
    @Test
    fun expandTwice_isIdempotent() {
        val truncated = asTruncated(
            BubbleTruncator.truncate(
                text = "一二三四五六七八九十十一十二",
                charBudget = 8,
                lineBudget = 3,
            ),
        )
        val once = BubbleTruncator.expand(truncated)
        val twice = BubbleTruncator.expand(once)
        assertEquals(once, twice)
        assertEquals((once as BubbleTruncationState.Expanded).snapshot,
            (twice as BubbleTruncationState.Expanded).snapshot)
    }

    /** 完整态请求展开：原样返回 Intact，不新造展开态。 */
    @Test
    fun expand_intactState_returnsUnchanged() {
        val intact = BubbleTruncator.truncate("晋，诸侯国也。")
        val after = BubbleTruncator.expand(intact)
        assertEquals(intact, after)
    }

    /** 收回：已展开态回到原截断快照，快照字段逐字一致。 */
    @Test
    fun collapse_restoresTruncatedSnapshot() {
        val truncated = asTruncated(
            BubbleTruncator.truncate(
                text = "甲乙丙丁戊己庚辛壬癸",
                charBudget = 6,
                lineBudget = 3,
            ),
        )
        val expanded = BubbleTruncator.expand(truncated)
        val back = BubbleTruncator.collapse(expanded)
        assertEquals(truncated, back)
    }

    // ---- 边界原因码 ----

    /** 空串：落 Failed(EMPTY)，原因码与定位说明非空。 */
    @Test
    fun emptyText_failedWithEmptyReason() {
        val failed = asFailed(BubbleTruncator.truncate(""))
        assertEquals(FailureReason.EMPTY, failed.reason)
        assertTrue("失败说明须非空", failed.detail.isNotBlank())
    }

    /** 纯空白（空格 / 制表 / 换行）：落 Failed(BLANK)，不拿空白串冒充完整态。 */
    @Test
    fun blankText_failedWithBlankReason() {
        val failed = asFailed(BubbleTruncator.truncate("   \t \n "))
        assertEquals(FailureReason.BLANK, failed.reason)
        assertTrue("失败说明须非空", failed.detail.isNotBlank())
    }

    /** 仅换行的文本同样按纯空白处理。 */
    @Test
    fun newlineOnly_failedWithBlankReason() {
        val failed = asFailed(BubbleTruncator.truncate("\n\n"))
        assertEquals(FailureReason.BLANK, failed.reason)
    }

    /** 超长拒绝：超出拒绝线落 Rejected(TOO_LONG)，带回实际长度，不硬切。 */
    @Test
    fun tooLong_rejectedWithLength() {
        val longText = "字".repeat(120)
        val rejected = asRejected(
            BubbleTruncator.truncate(longText, rejectAbove = 100),
        )
        assertEquals(TruncationRejectReason.TOO_LONG, rejected.reason)
        assertEquals(120, rejected.length)
        assertTrue("拒绝说明须带长度与拒绝线", rejected.detail.contains("120"))
    }

    /** 拒绝态请求展开：落 Failed(NOT_EXPANDABLE)，不静默变回完整文。 */
    @Test
    fun expand_rejectedState_notExpandable() {
        val rejected = asRejected(
            BubbleTruncator.truncate("字".repeat(120), rejectAbove = 100),
        )
        val failed = asFailed(BubbleTruncator.expand(rejected))
        assertEquals(FailureReason.NOT_EXPANDABLE, failed.reason)
    }

    /** 失败态请求展开：同样落 NOT_EXPANDABLE，保留原失败定位线索。 */
    @Test
    fun expand_failedState_notExpandable() {
        val failed = asFailed(BubbleTruncator.truncate(""))
        val after = asFailed(BubbleTruncator.expand(failed))
        assertEquals(FailureReason.NOT_EXPANDABLE, after.reason)
        assertTrue("说明须带原失败原因", after.detail.contains("EMPTY"))
    }

    // ---- 预算兜底 ----

    /** 非法预算（≤0）按默认值收口：长文仍按默认字数上限截断，保留字数等于默认上限。 */
    @Test
    fun nonPositiveBudget_fallsBackToDefault() {
        val cut = asTruncated(
            BubbleTruncator.truncate("字".repeat(60), charBudget = 0, lineBudget = 0),
        )
        assertEquals(BubbleTruncationBudget.MAX_CHARS, cut.keptChars)
        assertEquals(BubbleTruncationBudget.MAX_CHARS, cut.retainedText.length)
    }
}
