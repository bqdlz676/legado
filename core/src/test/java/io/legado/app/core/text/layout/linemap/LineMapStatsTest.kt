package io.legado.app.core.text.layout.linemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行号定位统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计计数与输入一致；附空输入全零。
 */
class LineMapStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        val blocks = listOf(
            Block.of(BlockKind.PARAGRAPH, lines = 2, heightPx = 0),
            Block.of(BlockKind.FIGURE, lines = 0, heightPx = 48),
            Block.of(BlockKind.BLANK, lines = 1, heightPx = 0),
            Block.of(BlockKind.NOTE, lines = 0, heightPx = 0),
        )
        val numbering = Numbering.number(blocks)
        val map = PageMap.pageMap(numbering, linesPerPage = 3)
        val anchors = listOf(
            Anchor.anchor(numbering, 1),
            Anchor.anchor(numbering, 4),
            Anchor.anchor(numbering, 7),
        )

        val stats = LineMapStats.summarize(blocks, numbering, map, anchors)

        assertEquals(4, stats.blockCount)
        assertEquals(6, stats.totalLines)
        assertEquals(2, stats.pageCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.overEndCount)
        assertEquals(2, stats.atBlockStartCount)
        assertEquals(1, stats.inBlockCount)
        assertEquals(0, stats.singlePageCount)
        assertEquals(1.5f, stats.averageLinesPerBlock, 0.0001f)
        assertEquals(2, stats.maxLinesPerBlock)
        assertEquals(1, stats.convertedBlockCount)
    }

    @Test
    fun `空输入统计全零`() {
        val numbering = Numbering.number(emptyList())
        val map = PageMap.pageMap(numbering, linesPerPage = 3)
        val stats = LineMapStats.summarize(emptyList(), numbering, map, emptyList())

        assertEquals(LineMapStats.Empty, stats)
        assertTrue(stats.pageCount == 0 && stats.totalLines == 0 && stats.blockCount == 0)
    }
}
