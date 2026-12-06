package io.legado.app.core.text.layout.piece

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 散篇统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：篇数、五类种类数、各标记次数、平均 / 最长篇行数、另页起篇数；
 * 附空输入全零兜底。
 */
class PieceStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        val pieces = listOf(
            Piece.of("1", "preface", 4, hasSignature = false, title = "序一"),
            Piece.of("2", "postscript", 6, hasSignature = true, title = "跋一"),
            Piece.of("3", "colophon", 12, hasSignature = false, title = "识语"),
            Piece.of("4", "letter", 2, hasSignature = true, title = ""),
            // 种类未知 + 行数非正：invalid 篇，不进行数 / 平均行数口径。
            Piece.of("5", "??", 0, hasSignature = false, title = "空篇"),
            Piece.of("6", "other", 12, hasSignature = false, title = "杂篇"),
        )

        val stats = PieceStats()
        for (piece in pieces) {
            val start = Start.start(piece, currentPageFilled = 0.3, minFreshLines = 8)
            val center = Center.center(piece, pageLines = 30)
            val signature = Signature.signature(piece, pageW = 300.0, signatureChars = 4, charWidthPx = 16.0)
            stats.record(piece, start, center, signature)
        }

        val snapshot = stats.snapshot()
        assertEquals(6, snapshot.pieceCount)
        assertEquals(1, snapshot.prefaceCount)
        assertEquals(1, snapshot.postscriptCount)
        assertEquals(1, snapshot.colophonCount)
        assertEquals(1, snapshot.letterCount)
        assertEquals(2, snapshot.otherCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.assumedCount)
        assertEquals(1, snapshot.untitledCount)
        assertEquals(0, snapshot.clampedCount)
        // 接排：4 行序一 / 6 行跋一 / 2 行书札，均 ≤8 行且当前页未满 → 3 条接排；
        // 另页起：12 行识语、非法篇、12 行杂篇 → 3 条。
        assertEquals(3, snapshot.inlineCount)
        assertEquals(3, snapshot.freshPageCount)
        assertEquals(1, snapshot.centeredCount)
        assertEquals(2, snapshot.signatureBlocksCount)
        // 非法篇居中裁决落 TOO_LONG 留痕；无落款：序一 / 识语 / 非法篇 / 杂篇 → 4 条。
        assertEquals(1, snapshot.tooLongCount)
        assertEquals(4, snapshot.noSignatureCount)
        assertEquals(0, snapshot.tooWideCount)
        assertEquals(12, snapshot.maxLineCount)
        assertEquals(7.2, snapshot.avgLineCount, 0.0)
    }

    @Test
    fun `空输入统计全零兜底`() {
        val snapshot = PieceStats().snapshot()
        assertEquals(PieceStats.Empty, snapshot)
        assertEquals(0, snapshot.maxLineCount)
        assertEquals(0.0, snapshot.avgLineCount, 0.0)
    }
}
