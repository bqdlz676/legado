package io.legado.app.core.text.layout.splitpoint

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 分卷统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：章数、份数、各标记次数、平均每份章数、最大 / 最小份字数、
 * 极差比例；附空输入全零兜底。
 */
class SplitStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        val chapters = listOf(
            Chapter.of(0, 100),
            Chapter.of(1, 60),
            Chapter.of(2, 40),
            Chapter.of(3, 120),
            Chapter.of(4, 0),
            Chapter.of(5, -8),
            Chapter.of(-1, 50),
        )
        val target = Target.of(parts = 3, byChars = 1)
        val result = Split.split(chapters, target)
        val report = Balance.balance(result.pieces.map { it.charCount })

        val stats = SplitStats()
        stats.record(chapters, target, result, report)
        val snapshot = stats.snapshot()

        assertEquals(7, snapshot.chapterCount)
        assertEquals(3, snapshot.partCount)
        assertEquals(2, snapshot.invalidCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(2, snapshot.emptyChapterCount)
        assertEquals(0, snapshot.assumedCount)
        assertEquals(0, snapshot.tooManyPartsCount)
        assertEquals(0, snapshot.emptyBookCount)
        assertEquals(2, snapshot.cutCount)
        // 实切三份字数为 100 / 100 / 120：极差 20，比例 20/120 ≈ 0.1667，未超 0.5 上限。
        assertEquals(0, snapshot.unevenCount)
        assertEquals(0, snapshot.emptyPieceCount)
        assertEquals(0, snapshot.singleCount)
        assertEquals(2.0, snapshot.avgChaptersPerPiece, 1e-9)
        assertEquals(120, snapshot.maxPieceChars)
        assertEquals(100, snapshot.minPieceChars)
        assertEquals(1.0 / 6.0, snapshot.spreadRatio, 1e-9)
    }

    @Test
    fun `空输入统计全零兜底`() {
        val snapshot = SplitStats().snapshot()
        assertEquals(SplitStats.Empty, snapshot)
        assertEquals(0, snapshot.chapterCount)
        assertEquals(0, snapshot.maxPieceChars)
        assertEquals(0, snapshot.minPieceChars)
        assertEquals(0.0, snapshot.spreadRatio, 1e-9)
    }
}
