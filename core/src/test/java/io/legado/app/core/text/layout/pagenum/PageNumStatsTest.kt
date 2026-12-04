package io.legado.app.core.text.layout.pagenum

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 页码统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：段数、总页数、四体例页数、七类标记次数、最长页码、重起段数；
 * 附空输入全零兜底。
 */
class PageNumStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        val segments = listOf(
            Segment(volume = 1, style = Style.HAN, startAt = 1, restartPerVolume = true,
                pageCount = 3, assumed = true),
            Segment(volume = 2, style = Style.ARABIC, startAt = 0, restartPerVolume = true, pageCount = 2),
            // 与上一段同卷：重叠卷号跳过，不产条目。
            Segment(volume = 2, style = Style.ROMAN_UPPER, startAt = 1, restartPerVolume = true, pageCount = 2),
            Segment(volume = 3, style = Style.ROMAN_UPPER, startAt = 3999, restartPerVolume = true, pageCount = 2),
        )

        val seq = Sequence.sequence(segments, SequenceMode.RESTART)
        val stats = PageNumStats.summarize(segments, seq)

        assertEquals(4, stats.segmentCount)
        assertEquals(7, stats.totalPages)
        assertEquals(3, stats.hanPages)
        assertEquals(3, stats.arabicPages)
        assertEquals(1, stats.romanUpperPages)
        assertEquals(0, stats.romanLowerPages)
        assertEquals(1, stats.invalidCount)
        assertEquals(3, stats.assumedCount)
        assertEquals(1, stats.romanOverflowCount)
        assertEquals(0, stats.overRangeCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.skippedCount)
        assertEquals(3, stats.restartedSegmentCount)
        assertEquals(9, stats.maxLabelLength)
    }

    @Test
    fun `空输入统计全零兜底`() {
        val seq = Sequence.sequence(emptyList(), SequenceMode.CONTINUE)
        val stats = PageNumStats.summarize(emptyList(), seq)

        assertEquals(PageNumStats.Empty, stats)
        assertEquals(0, stats.maxLabelLength)
    }
}
