package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 区间裁决器现状契约 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：补钉既有 HighlightSpanResolverTest 与
 * HighlightPinSpanContractTest 未覆盖的分支——跨两条既有区间的拆分、多区间覆盖的
 * 降级判定、校验前置顺序、撤销多命中与跨章节隔离。断言逐条回源
 * app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt 行号。
 *
 * 与 WB209 的 HighlightPinSpanContractTest 分工：既有件已钉常量、恰达上限、上界等于
 * 正文长、负长度跳过校验、枚举与密封分支构成、撤销路径畸形 / 倒置；本件只钉上述
 * 既有件漏测的裁决分支，不重复。
 */
class HighlightPin2SpanResolverContractTest {

    private companion object {
        const val CHAPTER = "ch1"
        const val TEXT_LENGTH = 100
    }

    // ---------- 拆分：横跨两条既有区间 ----------

    @Test
    fun `split spanning two existing keeps leftmost and rightmost remnants`() {
        // 被 pin：HighlightSpanResolver.kt:231 leftmost 取起点最小既有区间；:232 rightmost 取终点最大；
        // :234 before 仅在 leftmost.start < selection.start 时生成；:237 after 仅在 selection.end < it.end 时生成
        val existing = listOf(
            span(CHAPTER, 0, 10, HighlightMark.KEY_POINT),
            span(CHAPTER, 14, 24, HighlightMark.GOLD_MARK),
        )

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 6, 18),
            mark = HighlightMark.SECONDARY,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Split)
        val split = decision as HighlightDecision.Split
        assertEquals(0, split.before!!.start)
        assertEquals(6, split.before!!.end)
        assertEquals(HighlightMark.KEY_POINT, split.before!!.mark)
        assertEquals(18, split.after!!.start)
        assertEquals(24, split.after!!.end)
        assertEquals(HighlightMark.GOLD_MARK, split.after!!.mark)
        assertEquals(6, split.middle.start)
        assertEquals(18, split.middle.end)
        assertEquals(HighlightMark.SECONDARY, split.middle.mark)
    }

    // ---------- 覆盖：多区间降级判定 ----------

    @Test
    fun `overwritten downgraded when any existing mark dominates new mark`() {
        // 被 pin：HighlightSpanResolver.kt:126 选区整体吞并全部命中区间；:129 downgraded = matched.any { 既有档压过新档 }
        val existing = listOf(
            span(CHAPTER, 2, 6, HighlightMark.SECONDARY),
            span(CHAPTER, 10, 14, HighlightMark.COPPER_TAG),
        )

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 0, 20),
            mark = HighlightMark.LIGHT_NOTE,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Overwritten)
        val overwritten = decision as HighlightDecision.Overwritten
        assertEquals(2, overwritten.removed.size)
        assertTrue(overwritten.downgraded)
    }

    @Test
    fun `overwritten not downgraded when new mark dominates every existing`() {
        // 被 pin：HighlightSpanResolver.kt:129 既有档均不压过新档时 any 返回 false，downgraded = false
        val existing = listOf(
            span(CHAPTER, 2, 6, HighlightMark.SECONDARY),
            span(CHAPTER, 10, 14, HighlightMark.COPPER_TAG),
        )

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 0, 20),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Overwritten)
        assertFalse((decision as HighlightDecision.Overwritten).downgraded)
    }

    // ---------- 校验前置顺序 ----------

    @Test
    fun `cross paragraph reason takes precedence over negative offset`() {
        // 被 pin：HighlightSpanResolver.kt:184 chapterKeys.size > 1 先于 :190 负偏移判定；
        // 两条校验同时命中时取 CROSS_PARAGRAPH，不取 OUT_OF_BOUNDS
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = HighlightSelection(listOf("ch1", "ch2"), -5, -1),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Rejected)
        assertEquals(RejectReason.CROSS_PARAGRAPH, (decision as HighlightDecision.Rejected).reason)
    }

    @Test
    fun `negative end offset rejects out of bounds`() {
        // 被 pin：HighlightSpanResolver.kt:190 负偏移判定覆盖 start 与 end 两侧；end < 0 同样落 OUT_OF_BOUNDS
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 0, -1),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Rejected)
        assertEquals(RejectReason.OUT_OF_BOUNDS, (decision as HighlightDecision.Rejected).reason)
    }

    @Test
    fun `zero length selection at offset zero rejects zero length`() {
        // 被 pin：HighlightSpanResolver.kt:202 start == end 判 ZERO_LENGTH；起点 0 不构成例外
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 0, 0),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Rejected)
        assertEquals(RejectReason.ZERO_LENGTH, (decision as HighlightDecision.Rejected).reason)
    }

    // ---------- 撤销：多命中与跨章节隔离 ----------

    @Test
    fun `undo removes every matched span in one call`() {
        // 被 pin：HighlightSpanResolver.kt:157 matchedBy 归集同章节命中区间；:164 Removed 携带全部命中区间
        val existing = listOf(
            span(CHAPTER, 0, 10, HighlightMark.KEY_POINT),
            span(CHAPTER, 14, 24, HighlightMark.GOLD_MARK),
        )

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 5, 20),
        )

        assertTrue(decision is HighlightDecision.Removed)
        assertEquals(2, (decision as HighlightDecision.Removed).removed.size)
    }

    @Test
    fun `undo only removes spans in the selected chapter`() {
        // 被 pin：HighlightSpanResolver.kt:250 matchedBy 先比 chapterKey 再判真实相交；
        // 他章节区间不进命中集，撤销不跨章节吞并
        val existing = listOf(
            span(CHAPTER, 10, 20, HighlightMark.KEY_POINT),
            span("other", 10, 20, HighlightMark.GOLD_MARK),
        )

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 12, 18),
        )

        assertTrue(decision is HighlightDecision.Removed)
        val removed = (decision as HighlightDecision.Removed).removed
        assertEquals(1, removed.size)
        assertEquals(CHAPTER, removed.first().chapterKey)
    }

    // ---------- 夹具 ----------

    private fun span(chapter: String, start: Int, end: Int, mark: HighlightMark) =
        HighlightSpan(chapter, start, end, mark)

    private fun selection(chapter: String, start: Int, end: Int) =
        HighlightSelection(listOf(chapter), start, end)
}
