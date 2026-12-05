package io.legado.app.core.a2.window2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * window2 三件（WindowKernel2 / WindowAligner2 / Window2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：固定窗 / 滑动窗布局，日 / 周对齐，跨零点切分，空窗补位，
 * 越界事件裁切；区间非法、跨度 / 步长非正、负时刻判 INVALID。
 * 本层只落窗计数：测试不启线程、不读系统时钟，区间端点全部显式带入（UTC 纪元秒）。
 */
class Window2Test {

    private val epoch202601010000 = 1767225600L // 2026-01-01 00:00:00Z（周四）
    private val oneDay = 86400L

    /** 正例：固定窗 1 小时平铺一日，得 24 段，首段 [00:00, 01:00)。 */
    @Test
    fun fixedOneHourWindows() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + oneDay, WindowAlign2.NONE)
        assertEquals(24, layout.segs.size)
        assertEquals(epoch202601010000, layout.segs.first().start)
        assertEquals(epoch202601010000 + 3600, layout.segs.first().end)
        assertEquals(1767308400L, layout.segs.last().start)
        assertEquals(epoch202601010000 + oneDay, layout.segs.last().end)
    }

    /** 正例：滑动窗 1 小时、步长 30 分钟，窗口彼此重叠；起点依次 0 / 30 / 60 / 90 分。 */
    @Test
    fun slidingOverlap() {
        val layout = WindowKernel2.layoutSliding(3600, 1800, epoch202601010000, epoch202601010000 + 7200, WindowAlign2.NONE)
        assertEquals(4, layout.segs.size)
        assertEquals(
            listOf(epoch202601010000, epoch202601010000 + 1800, epoch202601010000 + 3600, epoch202601010000 + 5400),
            layout.segs.map { it.start },
        )
    }

    /** 正例：按日对齐，首窗回绕到当日 00:00，早于请求起点 01:00。 */
    @Test
    fun dayAlignment() {
        val layout = WindowKernel2.layoutFixed(oneDay, epoch202601010000 + 3600, epoch202601010000 + 2 * oneDay, WindowAlign2.DAY)
        assertEquals(epoch202601010000, layout.segs.first().start)
    }

    /** 正例：按周对齐，首窗回绕到当周周一 2025-12-29 00:00。 */
    @Test
    fun weekAlignment() {
        val layout = WindowKernel2.layoutFixed(7 * oneDay, epoch202601010000, epoch202601010000 + 14 * oneDay, WindowAlign2.WEEK)
        assertEquals(1766966400L, layout.segs.first().start) // 2025-12-29 00:00:00Z
    }

    /** 边界：跨零点长区间在 00:00 边界切成两段。 */
    @Test
    fun crossMidnightSplit() {
        val seg = WindowSeg2(1767308400L, 1767319200L, WindowMark2.PLAIN) // 23:00 → 次日 02:00
        val parts = WindowAligner2.splitMidnight(seg)
        assertEquals(2, parts.size)
        assertEquals(1767308400L, parts[0].start)
        assertEquals(1767312000L, parts[0].end)
        assertEquals(1767312000L, parts[1].start)
        assertEquals(1767319200L, parts[1].end)
    }

    /** 正例：事件落入对应桶，首桶 / 次桶各计 1。 */
    @Test
    fun eventCountedInBucket() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + oneDay, WindowAlign2.NONE)
        val agg = WindowKernel2.aggregate(listOf(epoch202601010000 + 100, epoch202601010000 + 3700), layout)
        assertEquals(1, agg.buckets[0].count)
        assertEquals(1, agg.buckets[1].count)
        assertFalse(agg.buckets[0].empty)
    }

    /** 边界：无事件的桶补位入列，paddedEmpty 记 2，回执记 ASSUMED。 */
    @Test
    fun emptyBucketPadded() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + 10800, WindowAlign2.NONE)
        val agg = WindowKernel2.aggregate(listOf(epoch202601010000 + 100), layout)
        assertEquals(3, agg.buckets.size)
        assertEquals(2, agg.paddedEmpty)
        assertEquals(WindowMark2.ASSUMED, agg.mark)
    }

    /** 钳制：落在布局整体区间之外的事件被裁切丢弃，droppedCount 记 2，回执 CLAMPED。 */
    @Test
    fun eventsOutsideRangeDropped() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + oneDay, WindowAlign2.NONE)
        val outside = listOf(epoch202601010000 - 100, epoch202601010000 + oneDay + 100)
        val agg = WindowKernel2.aggregate(outside, layout)
        assertEquals(2, agg.droppedCount)
        assertEquals(WindowMark2.CLAMPED, agg.mark)
    }

    /** 非法：起点晚于终点，布局回执 INVALID 且不出段。 */
    @Test
    fun invalidStartAfterEnd() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000 + oneDay, epoch202601010000, WindowAlign2.NONE)
        assertEquals(WindowMark2.INVALID, layout.mark)
        assertTrue(layout.segs.isEmpty())
    }

    /** 非法：窗口跨度 ≤0，布局回执 INVALID。 */
    @Test
    fun invalidSpanNonPositive() {
        val layout = WindowKernel2.layoutFixed(0, epoch202601010000, epoch202601010000 + oneDay, WindowAlign2.NONE)
        assertEquals(WindowMark2.INVALID, layout.mark)
    }

    /** 边界：周对齐首窗锚点为周一 2025-12-29 00:00。 */
    @Test
    fun weekAnchorMonday() {
        val layout = WindowKernel2.layoutFixed(oneDay, epoch202601010000, epoch202601010000 + 3 * oneDay, WindowAlign2.WEEK)
        assertEquals(1766966400L, layout.segs.first().start)
    }

    /** 正例：不对齐时滑动窗首窗起点即请求起点。 */
    @Test
    fun slidingFirstBucketAtAnchor() {
        val layout = WindowKernel2.layoutSliding(3600, 1800, epoch202601010000, epoch202601010000 + 3600, WindowAlign2.NONE)
        assertEquals(epoch202601010000, layout.segs.first().start)
    }

    /** 非法：事件时刻为负，聚合回执 INVALID 且不出桶。 */
    @Test
    fun invalidNegativeEvent() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + oneDay, WindowAlign2.NONE)
        val agg = WindowKernel2.aggregate(listOf(-1L), layout)
        assertEquals(WindowMark2.INVALID, agg.mark)
        assertTrue(agg.buckets.isEmpty())
    }

    /** 边界：固定窗平铺首尾相接，段间无空隙无重叠，末段止点等于布局终点。 */
    @Test
    fun fixedNoGapNoOverlap() {
        val layout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + 3 * 3600, WindowAlign2.NONE)
        assertEquals(3, layout.segs.size)
        for (i in 0 until layout.segs.size - 1) {
            assertEquals(layout.segs[i].end, layout.segs[i + 1].start)
        }
        assertEquals(epoch202601010000 + 3 * 3600, layout.segs.last().end)
    }

    /** 统计快照三态分桶对账：PLAIN / INVALID 布局各一，含空桶聚合一批，跨夜切分两段。 */
    @Test
    fun statsSnapshotBuckets() {
        val recorder = Window2Stats2Recorder()
        val plainLayout = WindowKernel2.layoutFixed(3600, epoch202601010000, epoch202601010000 + 7200, WindowAlign2.NONE)
        val badLayout = WindowKernel2.layoutFixed(0, epoch202601010000, epoch202601010000 + oneDay, WindowAlign2.NONE)
        recorder.recordLayout(plainLayout)
        recorder.recordLayout(badLayout)
        val agg = WindowKernel2.aggregate(listOf(epoch202601010000 + 100), plainLayout)
        recorder.recordAggregate(agg)
        recorder.recordSplit(WindowAligner2.splitMidnight(WindowSeg2(1767308400L, 1767319200L, WindowMark2.PLAIN)))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(2, snap.layoutCount)
        assertEquals(1, snap.aggregateCount)
        assertEquals(2, snap.bucketCount)
        assertEquals(1, snap.emptyBucketCount)
        assertEquals(2, snap.splitCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
    }
}
