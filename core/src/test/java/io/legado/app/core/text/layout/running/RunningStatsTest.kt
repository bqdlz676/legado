package io.legado.app.core.text.layout.running

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 页眉页脚统计单测：单次快照与输入一致、汇总累加、空序列归零。纯 JVM 夹具。
 */
class RunningStatsTest {

    // ⑪ 单次快照：各标记次数、可用高、关带数与输入一致。
    @Test
    fun `single record matches inputs`() {
        val band = RunningBand.of(40f, 30f, 10f, false, true, true)
        val reserve = Reserve.reserve(band, pageHeight = 300f, lineHeightPx = 20f)
        val slice = Slice.slice(band, pageIndex = 1, totalPages = 10)
        val han = HanPage.hanPage(1)

        val stats = RunningStats.record(band, reserve, slice, han)
        assertEquals(1, stats.pageCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.suppressedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.starvedCount)
        assertEquals(0, stats.mirroredCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(210f, stats.averageAvailableHeightPx, 1e-6f)
        assertEquals(210f, stats.minAvailableHeightPx, 1e-6f)
        assertEquals(0, stats.suppressedBandCount)
    }

    // 汇总：计数 / 关带数累加，可用高取均值与最小。
    @Test
    fun `aggregate sums counts and averages available height`() {
        val bandA = RunningBand.of(40f, 30f, 10f, false, true, true)
        val a = RunningStats.record(
            bandA,
            Reserve.reserve(bandA, pageHeight = 300f, lineHeightPx = 20f),
            Slice.slice(bandA, pageIndex = 1, totalPages = 10),
            HanPage.hanPage(1),
        )

        val bandB = RunningBand.of(-5f, 30f, -2f, false, true, false)
        val b = RunningStats.record(
            bandB,
            Reserve.reserve(bandB, pageHeight = 20f, lineHeightPx = 20f),
            Slice.slice(bandB, pageIndex = 2, totalPages = 10),
            HanPage.hanPage(10000),
        )

        val merged = RunningStats.aggregate(listOf(a, b))
        assertEquals(2, merged.pageCount)
        assertEquals(1, merged.invalidCount)
        assertEquals(1, merged.suppressedCount)
        assertEquals(1, merged.clampedCount)
        assertEquals(1, merged.starvedCount)
        assertEquals(1, merged.mirroredCount)
        assertEquals(1, merged.overCapCount)
        assertEquals(115f, merged.averageAvailableHeightPx, 1e-6f)
        assertEquals(20f, merged.minAvailableHeightPx, 1e-6f)
        assertEquals(1, merged.suppressedBandCount)
    }

    // 空序列汇总回 Empty，不除零。
    @Test
    fun `empty aggregate is Empty`() {
        val merged = RunningStats.aggregate(emptyList())
        assertEquals(RunningStats.Empty, merged)
        assertEquals(0, merged.pageCount)
        assertEquals(0f, merged.averageAvailableHeightPx, 1e-6f)
    }
}
