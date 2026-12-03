package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 区间裁决器现状契约 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：补钉既有 HighlightSpanResolverTest 未覆盖的
 * 边界（恰达上限、上界等于正文长、负长度跳过上界校验、撤销路径畸形既有区间 / 倒置选区）、
 * 拒绝原因枚举与裁决密封分支构成。断言逐条回源
 * app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt 行号。
 *
 * 与既有 HighlightSpanResolverTest 的分工：既有件已覆盖新增 / 覆盖 / 拆分 / 撤销 / 拒绝
 * 五条主路径与多数边界；本件只钉常量现状、枚举与密封分支构成，以及既有件漏测的边界分支。
 */
class HighlightPinSpanContractTest {

    private companion object {
        const val CHAPTER = "ch1"
        const val TEXT_LENGTH = 100
    }

    // ---------- 常量现状 ----------

    @Test
    fun `max selection length pins five hundred`() {
        // 被 pin：HighlightSpanResolver.kt:99 MAX_SELECTION_LENGTH = 500（兜底：规格未单列，沿用既有实现，不新增口径）
        assertEquals(500, HighlightSpanResolver.MAX_SELECTION_LENGTH)
    }

    // ---------- 长度 / 上界边界 ----------

    @Test
    fun `selection at exact max length applies added`() {
        // 被 pin：HighlightSpanResolver.kt:214 判定为 end - start > MAX_SELECTION_LENGTH 才拒绝；
        // 恰等于上限 500 不触发 TOO_LONG，落 Added
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 0, HighlightSpanResolver.MAX_SELECTION_LENGTH),
            mark = HighlightMark.KEY_POINT,
            textLength = 10_000,
        )

        assertTrue(decision is HighlightDecision.Added)
        val added = (decision as HighlightDecision.Added).span
        assertEquals(0, added.start)
        assertEquals(HighlightSpanResolver.MAX_SELECTION_LENGTH, added.end)
    }

    @Test
    fun `end equal text length stays within bounds`() {
        // 被 pin：HighlightSpanResolver.kt:208 仅 end > textLength 拒绝；end == textLength 为合法上界
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 0, TEXT_LENGTH),
            mark = HighlightMark.GOLD_MARK,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Added)
        assertEquals(TEXT_LENGTH, (decision as HighlightDecision.Added).span.end)
    }

    @Test
    fun `negative textLength disables upper bound check`() {
        // 被 pin：HighlightSpanResolver.kt:107 / :208 textLength 传负数表示不做长度上界校验；
        // 此处选区 300 未超单条上限，应落 Added 而非 OUT_OF_BOUNDS
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 0, 300),
            mark = HighlightMark.SECONDARY,
            textLength = -1,
        )

        assertTrue(decision is HighlightDecision.Added)
        assertEquals(300, (decision as HighlightDecision.Added).span.end)
    }

    // ---------- 拒绝原因枚举 ----------

    @Test
    fun `reject reason enum pins eight reasons in declaration order`() {
        // 被 pin：HighlightSpanResolver.kt:32 ZERO_LENGTH；:35 INVALID_RANGE；:38 OUT_OF_BOUNDS；
        // :41 TOO_LONG；:44 CROSS_PARAGRAPH；:47 EMPTY_UNDO_STACK；:50 NO_SPAN_HIT；:53 MALFORMED_EXISTING
        assertEquals(
            listOf(
                RejectReason.ZERO_LENGTH,
                RejectReason.INVALID_RANGE,
                RejectReason.OUT_OF_BOUNDS,
                RejectReason.TOO_LONG,
                RejectReason.CROSS_PARAGRAPH,
                RejectReason.EMPTY_UNDO_STACK,
                RejectReason.NO_SPAN_HIT,
                RejectReason.MALFORMED_EXISTING,
            ),
            RejectReason.entries.toList(),
        )
    }

    // ---------- 裁决密封分支 ----------

    @Test
    fun `decision sealed exhaustively covers five variants`() {
        // 被 pin：HighlightSpanResolver.kt:60 Added；:63 Overwritten；:73 Split；:83 Removed；:86 Rejected
        val span = span(CHAPTER, 10, 20, HighlightMark.KEY_POINT)
        val decisions: List<HighlightDecision> = listOf(
            HighlightDecision.Added(span),
            HighlightDecision.Overwritten(listOf(span), span, downgraded = false),
            HighlightDecision.Split(before = null, after = null, middle = span),
            HighlightDecision.Removed(listOf(span)),
            HighlightDecision.Rejected(RejectReason.ZERO_LENGTH, "选区长度为 0"),
        )

        val labels = decisions.map { decision ->
            when (decision) {
                is HighlightDecision.Added -> "Added"
                is HighlightDecision.Overwritten -> "Overwritten"
                is HighlightDecision.Split -> "Split"
                is HighlightDecision.Removed -> "Removed"
                is HighlightDecision.Rejected -> "Rejected"
            }
        }
        assertEquals(listOf("Added", "Overwritten", "Split", "Removed", "Rejected"), labels)
    }

    // ---------- 撤销路径既有件漏测边界 ----------

    @Test
    fun `undo malformed existing rejects malformed reason`() {
        // 被 pin：HighlightSpanResolver.kt:174-179 既有区间 start > end 判 MALFORMED_EXISTING；
        // :154 撤销路径同样先走 validate，本分支既有件只在 apply 路径覆盖
        val existing = listOf(HighlightSpan(CHAPTER, 10, 4, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 5, 8),
        )

        assertTrue(decision is HighlightDecision.Rejected)
        assertEquals(RejectReason.MALFORMED_EXISTING, (decision as HighlightDecision.Rejected).reason)
        assertTrue(decision.detail.isNotBlank())
    }

    @Test
    fun `undo inverted range rejects invalid range reason`() {
        // 被 pin：HighlightSpanResolver.kt:196-200 end < start 判 INVALID_RANGE；
        // :154 撤销路径复用同一 validate，既有件撤销路径只覆盖零长度与跨段落
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 10, 5),
        )

        assertTrue(decision is HighlightDecision.Rejected)
        assertEquals(RejectReason.INVALID_RANGE, (decision as HighlightDecision.Rejected).reason)
    }

    // ---------- 确定性 ----------

    @Test
    fun `same input yields deterministic equal decision`() {
        // 被 pin：HighlightSpanResolver.kt:109 裁决器为纯函数；同一 (existing, selection, mark, textLength)
        // 两次调用逐字段一致，不就地改动入参
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))
        val selection = selection(CHAPTER, 12, 18)

        val first = HighlightSpanResolver.resolveApply(existing, selection, HighlightMark.GOLD_MARK, TEXT_LENGTH)
        val second = HighlightSpanResolver.resolveApply(existing, selection, HighlightMark.GOLD_MARK, TEXT_LENGTH)

        assertEquals(first, second)
    }

    // ---------- 夹具 ----------

    private fun span(chapter: String, start: Int, end: Int, mark: HighlightMark) =
        HighlightSpan(chapter, start, end, mark)

    private fun selection(chapter: String, start: Int, end: Int) =
        HighlightSelection(listOf(chapter), start, end)
}
