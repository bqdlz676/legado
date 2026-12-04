package io.legado.app.core.text.layout.headmargin

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 书眉统计单测：单次快照与输入一致、汇总计数累加占列取均值最大、空序列归零。纯 JVM 夹具。
 */
class HeadMarginStatsTest {

    private fun recordA(): HeadMarginStats {
        val band = Band.of("HEAD", 30f, "红楼梦　第一卷", lineHeightPx = 20f)
        val content = Content.content("红楼梦", "第一卷", "第一回", HeadSide.HEAD)
        val align = Align.align(band, columnCount = 10, colPitchPx = 20f, textLen = 3, vertical = false)
        val stable = Stable.stable(band, band, volumeChanged = false)
        return HeadMarginStats.record(band, content, align, stable)
    }

    private fun recordB(): HeadMarginStats {
        val band = Band.of("SIDEBAR", -1f, "", lineHeightPx = 20f)
        val content = Content.content("", "", "", HeadSide.FOOT)
        val align = Align.align(band, columnCount = 10, colPitchPx = 20f, textLen = 12, vertical = false)
        val next = Band.of("FOOT", 30f, "别的题名", lineHeightPx = 20f)
        val stable = Stable.stable(band, next, volumeChanged = false)
        return HeadMarginStats.record(band, content, align, stable)
    }

    // ⑪ 单次快照：各标记次数、占列与输入一致。
    @Test
    fun `single record matches inputs`() {
        val stats = recordA()
        assertEquals(1, stats.pageCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.blankCount)
        assertEquals(0, stats.volumeMissingCount)
        assertEquals(0, stats.chapterMissingCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(0, stats.overflowCount)
        assertEquals(1, stats.sameCount)
        assertEquals(0, stats.driftCount)
        assertEquals(0, stats.volumeSwitchCount)
        assertEquals(3f, stats.averageOccupiedColumns, 1e-6f)
        assertEquals(3, stats.maxOccupiedColumns)
        assertEquals(0, stats.driftPageCount)
    }

    // 汇总：计数累加，占列取均值与最大，漂移页数同步累加。
    @Test
    fun `aggregate sums counts and averages occupied columns`() {
        val merged = HeadMarginStats.aggregate(listOf(recordA(), recordB()))
        assertEquals(2, merged.pageCount)
        assertEquals(1, merged.invalidCount)
        assertEquals(1, merged.assumedCount)
        assertEquals(1, merged.blankCount)
        assertEquals(1, merged.volumeMissingCount)
        assertEquals(1, merged.chapterMissingCount)
        assertEquals(1, merged.emptyCount)
        assertEquals(1, merged.overflowCount)
        assertEquals(1, merged.sameCount)
        assertEquals(1, merged.driftCount)
        assertEquals(0, merged.volumeSwitchCount)
        assertEquals(6.5f, merged.averageOccupiedColumns, 1e-6f)
        assertEquals(10, merged.maxOccupiedColumns)
        assertEquals(1, merged.driftPageCount)
    }

    // 空序列汇总回 Empty，不除零。
    @Test
    fun `empty aggregate is Empty`() {
        val merged = HeadMarginStats.aggregate(emptyList())
        assertEquals(HeadMarginStats.Empty, merged)
        assertEquals(0, merged.pageCount)
        assertEquals(0f, merged.averageOccupiedColumns, 1e-6f)
        assertEquals(0, merged.maxOccupiedColumns)
        assertEquals(0, merged.driftPageCount)
    }
}
