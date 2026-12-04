package io.legado.app.core.text.layout.piece

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 起排裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④短篇能容下标 inline；⑤容不下标 freshPage；⑥minFreshLines ≤0 回落 8 标
 * assumed、currentPageFilled 越界钳回标 clamped。每条用例标注改坏哪条规则会让它红。
 */
class StartTest {

    private fun piece(lineCount: Int, hasSignature: Boolean = false) =
        Piece.of(pieceId = "s", kindName = "preface", lineCount = lineCount, hasSignature = hasSignature, title = "序")

    @Test
    fun `短篇当前页未满接排 inline`() {
        // 改坏：短篇 + 有余量仍另起页，或接排 / 另页方式判反，即红。
        val decision = Start.start(piece = piece(3), currentPageFilled = 0.2, minFreshLines = 8)
        assertEquals(StartMode.INLINE, decision.mode)
        assertFalse(decision.invalid)
        assertFalse(decision.clamped)
    }

    @Test
    fun `超长篇或当前页已满另页起 freshPage`() {
        // 改坏：超阈值篇接排，或满页仍接排，即红。
        val longPiece = Start.start(piece = piece(20), currentPageFilled = 0.2, minFreshLines = 8)
        assertEquals(StartMode.FRESH_PAGE, longPiece.mode)

        val fullPage = Start.start(piece = piece(3), currentPageFilled = 1.0, minFreshLines = 8)
        assertEquals(StartMode.FRESH_PAGE, fullPage.mode)
    }

    @Test
    fun `阈值非正回落默认 8 并标 assumed`() {
        // 改坏：阈值 ≤0 未回落 8，或回落了不标 assumed / invalid，即红。
        val zero = Start.start(piece = piece(3), currentPageFilled = 0.2, minFreshLines = 0)
        assertEquals(8, zero.minFreshLines)
        assertTrue(zero.assumed)
        assertTrue(zero.invalid)

        val negative = Start.start(piece = piece(3), currentPageFilled = 0.2, minFreshLines = -4)
        assertEquals(8, negative.minFreshLines)
        assertTrue(negative.assumed)
    }

    @Test
    fun `填充比例越界钳回并标 clamped`() {
        // 改坏：>1 / <0 / NaN 未钳回，或钳了不标 clamped，即红。
        val tooHigh = Start.start(piece = piece(3), currentPageFilled = 1.5, minFreshLines = 8)
        assertTrue(tooHigh.clamped)

        val negative = Start.start(piece = piece(3), currentPageFilled = -0.2, minFreshLines = 8)
        assertTrue(negative.clamped)

        val nan = Start.start(piece = piece(3), currentPageFilled = Double.NaN, minFreshLines = 8)
        assertTrue(nan.clamped)
    }
}
