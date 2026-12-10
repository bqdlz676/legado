package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体子集体积预算裁决器单测（WB13）。
 *
 * 覆盖：恰好 200KB 边界、边界 +1 / −1 字节、远低上限、需裁剪给出建议上限、
 * CFF 与 TrueType 轮廓留痕差异、零字符拒绝、负值拒绝、超大字集、压缩后仍超限、
 * 余量计算、裁字无空间（骨架下限 / 单字超预算）、压缩率非法、复杂度与原始字节回传。
 * 纯 JVM 驱动 [FontSubsetBudgeter.adjudicate]，不依赖 Robolectric 与 Android 框架。
 */
class FontSubsetBudgeterTest {

    private companion object {
        const val BUDGET = 200L * 1024
        const val SAFETY = 16L * 1024
        const val RATIO = 0.5
    }

    private fun candidate(
        charsetSize: Int = 2000,
        glyphCount: Int = 2000,
        compressedBytes: Long = 100L * 1024,
        hasCff: Boolean = false,
        complexity: GlyphComplexity = GlyphComplexity.MODERATE,
    ) = FontSubsetCandidate(
        charsetSize = charsetSize,
        glyphCount = glyphCount,
        compressedBytes = compressedBytes,
        hasCff = hasCff,
        complexity = complexity,
    )

    // ---------- 边界：200KB 红线 ----------

    @Test
    fun `exactly budget bytes accepted with zero margin`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = BUDGET), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        val accepted = verdict as FontSubsetVerdict.Accepts
        assertEquals(BUDGET, accepted.budgetBytes)
        assertEquals(0L, accepted.marginBytes)
        assertTrue(accepted.isTight)
    }

    @Test
    fun `one byte over budget does not accept`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 4000, glyphCount = 4000, compressedBytes = BUDGET + 1),
            RATIO,
        )

        assertFalse(verdict is FontSubsetVerdict.Accepts)
        assertTrue(verdict is FontSubsetVerdict.NeedsSubset)
    }

    @Test
    fun `one byte below budget accepted with one byte margin`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = BUDGET - 1), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        assertEquals(1L, (verdict as FontSubsetVerdict.Accepts).marginBytes)
    }

    @Test
    fun `far below budget accepts with full margin`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = 50L * 1024), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        val accepted = verdict as FontSubsetVerdict.Accepts
        assertEquals(BUDGET - 50L * 1024, accepted.marginBytes)
        assertFalse(accepted.isTight)
    }

    @Test
    fun `margin bytes exact for mid-size subset`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = 120L * 1024), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        assertEquals(80L * 1024, (verdict as FontSubsetVerdict.Accepts).marginBytes)
    }

    @Test
    fun `tight flag raised below safety margin`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = 190L * 1024), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        val accepted = verdict as FontSubsetVerdict.Accepts
        assertEquals(10L * 1024, accepted.marginBytes)
        assertTrue(accepted.isTight)
        assertTrue(accepted.marginBytes < SAFETY)
    }

    // ---------- 需裁剪 ----------

    @Test
    fun `needs subset gives suggested char limit`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 4000, glyphCount = 4000, compressedBytes = 400L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.NeedsSubset)
        val needs = verdict as FontSubsetVerdict.NeedsSubset
        assertEquals(2000, needs.suggestedCharLimit)
        assertTrue(needs.suggestedCharLimit < needs.charsetSize)
        assertEquals(200L * 1024, needs.excessBytes)
    }

    @Test
    fun `huge charset still needs subset with smaller limit`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 20000, glyphCount = 20000, compressedBytes = 400L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.NeedsSubset)
        val needs = verdict as FontSubsetVerdict.NeedsSubset
        assertEquals(10000, needs.suggestedCharLimit)
        assertTrue(needs.suggestedCharLimit < needs.charsetSize)
    }

    @Test
    fun `compressed still over budget reports excess bytes`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 3000, glyphCount = 3000, compressedBytes = 250L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.NeedsSubset)
        assertEquals(50L * 1024, (verdict as FontSubsetVerdict.NeedsSubset).excessBytes)
    }

    @Test
    fun `suggested limit never reaches full charset`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 1000, glyphCount = 1000, compressedBytes = 300L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.NeedsSubset)
        val needs = verdict as FontSubsetVerdict.NeedsSubset
        assertTrue(needs.suggestedCharLimit < needs.charsetSize)
        assertTrue(needs.suggestedCharLimit >= 1)
    }

    // ---------- 轮廓类别：CFF vs TrueType ----------

    @Test
    fun `cff and truetype candidates keep outline flag distinct`() {
        val cff = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 4000, glyphCount = 4000, compressedBytes = 300L * 1024, hasCff = true),
            RATIO,
        )
        val truetype = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 4000, glyphCount = 4000, compressedBytes = 300L * 1024, hasCff = false),
            RATIO,
        )

        assertTrue(cff is FontSubsetVerdict.NeedsSubset)
        assertTrue(truetype is FontSubsetVerdict.NeedsSubset)
        assertTrue((cff as FontSubsetVerdict.NeedsSubset).hasCff)
        assertFalse((truetype as FontSubsetVerdict.NeedsSubset).hasCff)
    }

    @Test
    fun `outline flag carried into accepts verdict`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(hasCff = true), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        assertTrue((verdict as FontSubsetVerdict.Accepts).hasCff)
    }

    // ---------- 拒绝：入参非法 ----------

    @Test
    fun `zero charset rejected with reason code`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(charsetSize = 0), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(BudgetReason.ZERO_CHARSET, (verdict as FontSubsetVerdict.Rejected).reason)
    }

    @Test
    fun `negative glyph count rejected`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(glyphCount = -1), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(BudgetReason.NEGATIVE_GLYPH_COUNT, (verdict as FontSubsetVerdict.Rejected).reason)
    }

    @Test
    fun `negative compressed bytes rejected`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = -1L), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(
            BudgetReason.NEGATIVE_COMPRESSED_BYTES,
            (verdict as FontSubsetVerdict.Rejected).reason,
        )
    }

    @Test
    fun `zero compression ratio rejected`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(), 0.0)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(
            BudgetReason.INVALID_COMPRESSION_RATIO,
            (verdict as FontSubsetVerdict.Rejected).reason,
        )
    }

    @Test
    fun `compression ratio above one rejected`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(), 1.5)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(
            BudgetReason.INVALID_COMPRESSION_RATIO,
            (verdict as FontSubsetVerdict.Rejected).reason,
        )
    }

    // ---------- 拒绝：裁字无空间 ----------

    @Test
    fun `minimal glyphs over budget rejected no trim headroom`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 2000, glyphCount = 90, compressedBytes = 250L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(BudgetReason.NO_TRIM_HEADROOM, (verdict as FontSubsetVerdict.Rejected).reason)
    }

    @Test
    fun `single character over budget rejected no trim headroom`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 1, glyphCount = 1, compressedBytes = 250L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(BudgetReason.NO_TRIM_HEADROOM, (verdict as FontSubsetVerdict.Rejected).reason)
    }

    // ---------- 回传字段 ----------

    @Test
    fun `complexity propagated to accepts verdict`() {
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(complexity = GlyphComplexity.COMPLEX),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        assertEquals(GlyphComplexity.COMPLEX, (verdict as FontSubsetVerdict.Accepts).complexity)
    }

    @Test
    fun `estimated uncompressed bytes derived from explicit ratio`() {
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = 100L * 1024), RATIO)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        assertEquals(200L * 1024, (verdict as FontSubsetVerdict.Accepts).estimatedUncompressedBytes)
    }
}
