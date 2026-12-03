package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleTruncator] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [BubbleTruncator] / [BubbleTruncationState]
 * 既有公开入口的分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；阈值沿用
 * [BubbleTruncationBudget] 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（完整 / 句读边界 / 硬切）、边界值（拒绝线等值、非正预算兜底）、
 * 拒绝分支（超长 Rejected、空 / 空白 / 不可展开 Failed）、幂等与确定序（重复展开、非展开态收回原样）。
 */
class BubbleTruncatorPinContractTest {

    // ---- 取型助手：取型失败即红，不拿 null 兜底 ----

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

    // ---- 正常路径 ----

    /** 双阈值内短文本：落 Intact，原文逐字保留。 */
    @Test
    fun pin_intact_withinBudget_keepsOriginal() {
        // BubbleTruncator.kt:72-73 双阈值均未超 → Intact(text)
        // BubbleTruncationState.kt:119-121 Intact.fullText 即上屏原文
        val state = BubbleTruncator.truncate("晋，诸侯国也。")
        val intact = asIntact(state)
        assertEquals("晋，诸侯国也。", intact.fullText)
    }

    /** 句读边界：预算内最后一个句读标点后收口，非硬切，记字数档先触发。 */
    @Test
    fun pin_sentenceEnd_boundary_retainedAfterEnder() {
        // BubbleTruncator.kt:156-159 句读标点后收口 → SENTENCE_END
        // BubbleTruncator.kt:77 行边界未先到 → TriggerKind.CHAR_BUDGET
        // BubbleTruncator.kt:89 句读边界 hardCut = false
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

    /** 无句读也无换行：退硬位置切到字数预算，标 HARD 边界与 hardCut。 */
    @Test
    fun pin_hardCut_noSemanticBoundary() {
        // BubbleTruncator.kt:166 找不到语义边界 → substring(0, safeLimit) HARD
        // BubbleTruncator.kt:89 hardCut 由 HARD 边界派生为 true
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

    // ---- 边界值：超长拒绝线等值 ----

    /** 拒绝线按「>」判定：长度等于拒绝线不拒绝；超出才落 Rejected 并带回实际长度。 */
    @Test
    fun pin_rejectLine_equalBoundary_notRejected_overRejectedRejected() {
        // BubbleTruncator.kt:55 text.length > rejectLine 才拒绝（等值不触发）
        // BubbleTruncator.kt:56-60 Rejected 带 reason=TOO_LONG 与 length
        val equal = BubbleTruncator.truncate("字".repeat(100), rejectAbove = 100)
        assertTrue("长度等于拒绝线不得落拒绝态", equal !is BubbleTruncationState.Rejected)
        assertTrue("等值长度仍按预算走截断 / 完整路径", equal is BubbleTruncationState.Truncated)

        val over = asRejected(
            BubbleTruncator.truncate("字".repeat(101), rejectAbove = 100),
        )
        assertEquals(TruncationRejectReason.TOO_LONG, over.reason)
        assertEquals(101, over.length)
        assertTrue("拒绝说明须带实际长度", over.detail.contains("101"))
    }

    // ---- 拒绝 / 失败分支 ----

    /** 空串落 Failed(EMPTY)；纯空白落 Failed(BLANK)，均不补默认占位。 */
    @Test
    fun pin_failedEmpty_andBlank() {
        // BubbleTruncator.kt:38-43 空串闸 → Failed(EMPTY)
        val empty = asFailed(BubbleTruncator.truncate(""))
        assertEquals(FailureReason.EMPTY, empty.reason)
        assertTrue("失败说明须非空", empty.detail.isNotBlank())

        // BubbleTruncator.kt:46-51 纯空白闸 → Failed(BLANK)
        val blank = asFailed(BubbleTruncator.truncate("   \t \n "))
        assertEquals(FailureReason.BLANK, blank.reason)
        assertTrue("失败说明须带字符数定位", blank.detail.isNotBlank())
    }

    /** 拒绝态 / 失败态请求展开：落 Failed(NOT_EXPANDABLE)，不静默变回完整文。 */
    @Test
    fun pin_expandRejectedAndFailed_notExpandable() {
        // BubbleTruncator.kt:111-115 Rejected 不可展开 → Failed(NOT_EXPANDABLE)
        val rejected = asRejected(
            BubbleTruncator.truncate("字".repeat(120), rejectAbove = 100),
        )
        val fromRejected = asFailed(BubbleTruncator.expand(rejected))
        assertEquals(FailureReason.NOT_EXPANDABLE, fromRejected.reason)

        // BubbleTruncator.kt:117-121 Failed 不可展开 → Failed(NOT_EXPANDABLE)
        val failed = asFailed(BubbleTruncator.truncate(""))
        val fromFailed = asFailed(BubbleTruncator.expand(failed))
        assertEquals(FailureReason.NOT_EXPANDABLE, fromFailed.reason)
        assertTrue("说明须带回原失败原因", fromFailed.detail.contains("EMPTY"))
    }

    // ---- 幂等 / 确定序 ----

    /** 重复展开幂等：二次展开回到同一展开态与同一快照，不重复包装。 */
    @Test
    fun pin_expandExpanded_isIdempotent_sameSnapshot() {
        // BubbleTruncator.kt:105-106 Expanded 重复展开 → 原样返回自身
        val truncated = asTruncated(
            BubbleTruncator.truncate(
                text = "一二三四五六七八九十十一十二",
                charBudget = 8,
                lineBudget = 3,
            ),
        )
        val once = asExpanded(BubbleTruncator.expand(truncated))
        val twice = asExpanded(BubbleTruncator.expand(once))
        assertEquals(once, twice)
        assertEquals(once.snapshot, twice.snapshot)
    }

    /** 收回仅对展开态生效；Intact / Failed 等非展开态原样返回，不新造截断结论。 */
    @Test
    fun pin_collapseNonExpanded_returnsUnchanged() {
        // BubbleTruncator.kt:127-129 collapse：Expanded → snapshot；else → 原样返回
        val intact = BubbleTruncator.truncate("晋，诸侯国也。")
        assertEquals(intact, BubbleTruncator.collapse(intact))

        val failed = BubbleTruncator.truncate("")
        assertEquals(failed, BubbleTruncator.collapse(failed))
    }

    // ---- 非正预算兜底 ----

    /** 非正字数 / 行数 / 拒绝线预算按默认值收口，不把非法配置混进正常结论。 */
    @Test
    fun pin_nonPositiveBudgets_fallbackToDefaults() {
        // BubbleTruncator.kt:54 rejectAbove ≤ 0 → 默认拒绝线
        // BubbleTruncator.kt:64-65 charBudget / lineBudget ≤ 0 → 默认上限
        val cut = asTruncated(
            BubbleTruncator.truncate(
                text = "字".repeat(60),
                charBudget = 0,
                lineBudget = 0,
                rejectAbove = 0,
            ),
        )
        assertEquals(BubbleTruncationBudget.MAX_CHARS, cut.keptChars)
        assertEquals(BubbleTruncationBudget.MAX_CHARS, cut.retainedText.length)
    }

    // ---- 冻结常量 ----

    /** 三项默认阈值沿用既有实现，不新增口径；钉当前取值防漂移。 */
    @Test
    fun pin_defaultBudgetConstants_frozen() {
        // BubbleTruncationState.kt:26 MAX_LINES = 3（锚切片-02:6「2~3 行」取上限）
        assertEquals(3, BubbleTruncationBudget.MAX_LINES)
        // BubbleTruncationState.kt:33 MAX_CHARS = 48（兜底：16 字 × 3 行）
        assertEquals(48, BubbleTruncationBudget.MAX_CHARS)
        // BubbleTruncationState.kt:40 REJECT_ABOVE_CHARS = 20_000（兜底：约一章短文量级）
        assertEquals(20_000, BubbleTruncationBudget.REJECT_ABOVE_CHARS)
    }
}
