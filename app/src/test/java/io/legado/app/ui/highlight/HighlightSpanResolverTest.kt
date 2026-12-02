package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 落文 · 高亮五档标记区间裁决器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖五条裁决分支（新增 / 覆盖 / 拆分 / 撤销 / 拒绝）与空选区、零长度、
 * 越界、跨段落、超长、空栈撤销、畸形既有区间等边界；断言全部落到具体坐标、
 * 档位或拒绝原因，不做非空类假断言。
 */
class HighlightSpanResolverTest {

    private companion object {
        const val CHAPTER = "ch1"
        const val TEXT_LENGTH = 100
    }

    // ---------- 主路径：新增 ----------

    @Test
    fun `apply disjoint selection yields Added with proposed mark`() {
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 30, 40),
            mark = HighlightMark.GOLD_MARK,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Added)
        val added = (decision as HighlightDecision.Added).span
        assertEquals(CHAPTER, added.chapterKey)
        assertEquals(30, added.start)
        assertEquals(40, added.end)
        assertEquals(HighlightMark.GOLD_MARK, added.mark)
    }

    @Test
    fun `apply adjacent span does not merge and still adds`() {
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 20, 30),
            mark = HighlightMark.SECONDARY,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Added)
        val added = (decision as HighlightDecision.Added).span
        assertEquals(20, added.start)
        assertEquals(30, added.end)
    }

    @Test
    fun `apply selection in another chapter does not interact`() {
        val existing = listOf(span("other", 0, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 0, 20),
            mark = HighlightMark.COPPER_TAG,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Added)
        assertEquals(CHAPTER, (decision as HighlightDecision.Added).span.chapterKey)
    }

    // ---------- 主路径：覆盖 ----------

    @Test
    fun `apply selection containing whole span overwrites old mark`() {
        val existing = listOf(span(CHAPTER, 12, 18, HighlightMark.SECONDARY))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 10, 20),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Overwritten)
        val overwritten = decision as HighlightDecision.Overwritten
        assertEquals(1, overwritten.removed.size)
        assertEquals(10, overwritten.added.start)
        assertEquals(20, overwritten.added.end)
        assertEquals(HighlightMark.KEY_POINT, overwritten.added.mark)
        assertFalse(overwritten.downgraded)
    }

    @Test
    fun `overwritten flags downgrade when new mark is lower priority`() {
        val existing = listOf(span(CHAPTER, 12, 18, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 10, 20),
            mark = HighlightMark.LIGHT_NOTE,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Overwritten)
        assertTrue((decision as HighlightDecision.Overwritten).downgraded)
    }

    @Test
    fun `apply two contained spans are both overwritten`() {
        val existing = listOf(
            span(CHAPTER, 2, 6, HighlightMark.GOLD_MARK),
            span(CHAPTER, 10, 14, HighlightMark.COPPER_TAG),
        )

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 0, 20),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Overwritten)
        assertEquals(2, (decision as HighlightDecision.Overwritten).removed.size)
    }

    // ---------- 主路径：拆分 ----------

    @Test
    fun `apply selection contained inside existing splits both remnants`() {
        val existing = listOf(span(CHAPTER, 0, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 8, 12),
            mark = HighlightMark.SECONDARY,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Split)
        val split = decision as HighlightDecision.Split
        assertEquals(0, split.before!!.start)
        assertEquals(8, split.before!!.end)
        assertEquals(HighlightMark.KEY_POINT, split.before!!.mark)
        assertEquals(12, split.after!!.start)
        assertEquals(20, split.after!!.end)
        assertEquals(HighlightMark.KEY_POINT, split.after!!.mark)
        assertEquals(8, split.middle.start)
        assertEquals(12, split.middle.end)
        assertEquals(HighlightMark.SECONDARY, split.middle.mark)
    }

    @Test
    fun `apply left partial overlap keeps only after remnant`() {
        val existing = listOf(span(CHAPTER, 4, 10, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 0, 6),
            mark = HighlightMark.GOLD_MARK,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Split)
        val split = decision as HighlightDecision.Split
        assertNull(split.before)
        assertEquals(6, split.after!!.start)
        assertEquals(10, split.after!!.end)
        assertEquals(0, split.middle.start)
        assertEquals(6, split.middle.end)
    }

    @Test
    fun `apply right partial overlap keeps only before remnant`() {
        val existing = listOf(span(CHAPTER, 0, 6, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveApply(
            existing = existing,
            selection = selection(CHAPTER, 4, 10),
            mark = HighlightMark.COPPER_TAG,
            textLength = TEXT_LENGTH,
        )

        assertTrue(decision is HighlightDecision.Split)
        val split = decision as HighlightDecision.Split
        assertEquals(0, split.before!!.start)
        assertEquals(4, split.before!!.end)
        assertNull(split.after)
        assertEquals(4, split.middle.start)
        assertEquals(10, split.middle.end)
    }

    // ---------- 主路径：撤销 ----------

    @Test
    fun `undo matched span removes it`() {
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 12, 18),
        )

        assertTrue(decision is HighlightDecision.Removed)
        assertEquals(1, (decision as HighlightDecision.Removed).removed.size)
    }

    @Test
    fun `undo empty stack rejects with empty undo stack reason`() {
        val decision = HighlightSpanResolver.resolveUndo(
            existing = emptyList(),
            selection = selection(CHAPTER, 12, 18),
        )

        assertRejected(decision, RejectReason.EMPTY_UNDO_STACK)
    }

    @Test
    fun `undo selection hitting nothing rejects with no span hit reason`() {
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 30, 40),
        )

        assertRejected(decision, RejectReason.NO_SPAN_HIT)
    }

    // ---------- 边界：选区非法 ----------

    @Test
    fun `zero length selection rejects with zero length reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 5, 5),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertRejected(decision, RejectReason.ZERO_LENGTH)
    }

    @Test
    fun `negative offset rejects with out of bounds reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, -1, 5),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertRejected(decision, RejectReason.OUT_OF_BOUNDS)
    }

    @Test
    fun `end beyond text length rejects with out of bounds reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 5, 25),
            mark = HighlightMark.KEY_POINT,
            textLength = 20,
        )

        assertRejected(decision, RejectReason.OUT_OF_BOUNDS)
    }

    @Test
    fun `inverted range rejects with invalid range reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 10, 5),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertRejected(decision, RejectReason.INVALID_RANGE)
    }

    @Test
    fun `overlong selection rejects with too long reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = selection(CHAPTER, 0, HighlightSpanResolver.MAX_SELECTION_LENGTH + 1),
            mark = HighlightMark.KEY_POINT,
            textLength = 10_000,
        )

        assertRejected(decision, RejectReason.TOO_LONG)
    }

    @Test
    fun `cross paragraph selection rejects with cross paragraph reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = HighlightSelection(listOf("ch1", "ch2"), 5, 10),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertRejected(decision, RejectReason.CROSS_PARAGRAPH)
    }

    @Test
    fun `blank chapter list rejects with invalid range reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = emptyList(),
            selection = HighlightSelection(emptyList(), 5, 10),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertRejected(decision, RejectReason.INVALID_RANGE)
    }

    @Test
    fun `malformed existing span rejects with malformed reason`() {
        val decision = HighlightSpanResolver.resolveApply(
            existing = listOf(HighlightSpan(CHAPTER, 10, 4, HighlightMark.KEY_POINT)),
            selection = selection(CHAPTER, 5, 8),
            mark = HighlightMark.KEY_POINT,
            textLength = TEXT_LENGTH,
        )

        assertRejected(decision, RejectReason.MALFORMED_EXISTING)
    }

    @Test
    fun `undo zero length selection rejects with zero length reason`() {
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = selection(CHAPTER, 5, 5),
        )

        assertRejected(decision, RejectReason.ZERO_LENGTH)
    }

    @Test
    fun `undo cross paragraph selection rejects with cross paragraph reason`() {
        val existing = listOf(span(CHAPTER, 10, 20, HighlightMark.KEY_POINT))

        val decision = HighlightSpanResolver.resolveUndo(
            existing = existing,
            selection = HighlightSelection(listOf("ch1", "ch2"), 12, 18),
        )

        assertRejected(decision, RejectReason.CROSS_PARAGRAPH)
    }

    // ---------- 枚举口径 ----------

    @Test
    fun `mark count matches companion constant`() {
        assertEquals(HighlightMark.MARK_COUNT, HighlightMark.entries.size)
    }

    @Test
    fun `higher priority mark dominates lower but not itself`() {
        assertTrue(HighlightMark.KEY_POINT.dominates(HighlightMark.LIGHT_NOTE))
        assertFalse(HighlightMark.LIGHT_NOTE.dominates(HighlightMark.KEY_POINT))
        assertFalse(HighlightMark.KEY_POINT.dominates(HighlightMark.KEY_POINT))
    }

    @Test
    fun `all five marks are mutually exclusive`() {
        assertTrue(HighlightMark.entries.all { it.mutuallyExclusive })
    }

    @Test
    fun `color tokens are pairwise distinct and registered in contract file`() {
        val contract = projectFile("docs/契约-设计token.json").readText()
        val tokens = HighlightMark.entries.map { it.colorToken }

        assertEquals(tokens.distinct().size, tokens.size)
        tokens.forEach { token ->
            assertTrue("契约 token 缺失：$token", contract.contains("\"$token\""))
        }
    }

    @Test
    fun `fromColorToken round trips known token and returns null for unknown`() {
        assertEquals(HighlightMark.KEY_POINT, HighlightMark.fromColorToken("text-accent"))
        assertEquals(HighlightMark.GOLD_MARK, HighlightMark.fromColorToken("brand-gold"))
        assertNull(HighlightMark.fromColorToken("not-a-token"))
    }

    // ---------- 夹具 ----------

    private fun span(chapter: String, start: Int, end: Int, mark: HighlightMark) =
        HighlightSpan(chapter, start, end, mark)

    private fun selection(chapter: String, start: Int, end: Int) =
        HighlightSelection(listOf(chapter), start, end)

    private fun assertRejected(decision: HighlightDecision, reason: RejectReason) {
        assertTrue(decision is HighlightDecision.Rejected)
        val rejected = decision as HighlightDecision.Rejected
        assertEquals(reason, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    private fun projectFile(path: String): File =
        sequenceOf(File(path), File("app/$path"), File("../$path"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $path")
}
