package io.legado.app.core.timelinedeepen

import io.legado.app.core.timelinedeepen.density.DensityBand
import io.legado.app.core.timelinedeepen.density.DensityEvent
import io.legado.app.core.timelinedeepen.density.DensityReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * timelinedeepen/density 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空表、坏 id、非法桶宽 / 上限、同桶归集、跨桶时长拆分、空桶保留、
 * 上限自动加宽、倒置归一、单点落桶、时间戳回传。
 */
class DensityTest {

    private fun ev(id: String, startMs: Long, endMs: Long): DensityEvent =
        DensityEvent(id = id, startMs = startMs, endMs = endMs)

    @Test
    fun `空表出空回执而非崩溃`() {
        val report = DensityBand.build(emptyList(), bucketWidthMs = 100, maxBuckets = 10, nowMs = 7)
        assertTrue(report is DensityReport.Empty)
    }

    @Test
    fun `空id与重复id判非法并留痕`() {
        val report = DensityBand.build(
            listOf(ev("  ", 0, 10), ev("a", 0, 10), ev("a", 20, 30)),
            bucketWidthMs = 100,
            maxBuckets = 10,
            nowMs = 7,
        )
        assertTrue(report is DensityReport.InvalidParameter)
        val invalid = report as DensityReport.InvalidParameter
        assertEquals(2, invalid.badIds.size)
        assertTrue(invalid.badIds.contains("a"))
        assertTrue(invalid.badIds.contains("<空id>"))
    }

    @Test
    fun `桶宽非正判参数非法`() {
        val report = DensityBand.build(listOf(ev("a", 0, 10)), bucketWidthMs = 0, maxBuckets = 10, nowMs = 7)
        assertTrue(report is DensityReport.InvalidParameter)
    }

    @Test
    fun `桶数上限小于1判参数非法`() {
        val report = DensityBand.build(listOf(ev("a", 0, 10)), bucketWidthMs = 100, maxBuckets = 0, nowMs = 7)
        assertTrue(report is DensityReport.InvalidParameter)
    }

    @Test
    fun `同桶事件数与重叠时长归集`() {
        val report = DensityBand.build(
            listOf(ev("a", 0, 100), ev("b", 20, 80)),
            bucketWidthMs = 1000,
            maxBuckets = 10,
            nowMs = 7,
        )
        val success = report as DensityReport.Success
        assertEquals(1, success.buckets.size)
        assertEquals(2, success.buckets.first().eventCount)
        assertEquals(160L, success.totalDurationMs)
        assertEquals(160L, success.buckets.first().totalDurationMs)
    }

    @Test
    fun `跨桶事件按时长拆分且全桶守恒`() {
        val report = DensityBand.build(
            listOf(ev("a", 0, 100), ev("b", 20, 80)),
            bucketWidthMs = 50,
            maxBuckets = 10,
            nowMs = 7,
        )
        val success = report as DensityReport.Success
        assertEquals(2, success.buckets.size)
        assertEquals(listOf("a", "b"), success.buckets[0].eventIds)
        assertEquals(80L, success.buckets[0].totalDurationMs)
        assertEquals(listOf("a", "b"), success.buckets[1].eventIds)
        assertEquals(80L, success.buckets[1].totalDurationMs)
        assertEquals(160L, success.totalDurationMs)
    }

    @Test
    fun `空桶原位保留不跳号`() {
        val report = DensityBand.build(
            listOf(ev("a", 0, 10), ev("b", 90, 100)),
            bucketWidthMs = 10,
            maxBuckets = 100,
            nowMs = 7,
        )
        val success = report as DensityReport.Success
        assertEquals(10, success.buckets.size)
        assertTrue(success.buckets[3].isEmpty)
        assertEquals(0L, success.buckets[3].totalDurationMs)
        assertEquals(listOf("b"), success.buckets[9].eventIds)
    }

    @Test
    fun `桶数超限自动加宽且不超上限`() {
        val report = DensityBand.build(
            listOf(ev("a", 0, 100)),
            bucketWidthMs = 10,
            maxBuckets = 3,
            nowMs = 7,
        )
        val success = report as DensityReport.Success
        assertTrue(success.escalated)
        assertEquals(3, success.buckets.size)
        assertEquals(34L, success.bucketWidthMs)
    }

    @Test
    fun `倒置区间归一后归集`() {
        val report = DensityBand.build(
            listOf(ev("x", 80, 20)),
            bucketWidthMs = 1000,
            maxBuckets = 10,
            nowMs = 7,
        )
        val success = report as DensityReport.Success
        assertEquals(60L, success.totalDurationMs)
        assertEquals(listOf("x"), success.buckets.first().eventIds)
    }

    @Test
    fun `单点事件落桶且时长为零`() {
        val report = DensityBand.build(
            listOf(ev("z", 50, 50)),
            bucketWidthMs = 10,
            maxBuckets = 100,
            nowMs = 7,
        )
        val success = report as DensityReport.Success
        // 事件两端相等属单点簇：网格退化为一桶，桶下标为 0，时长记 0。
        assertEquals(1, success.buckets[0].eventCount)
        assertEquals(0L, success.buckets[0].totalDurationMs)
        assertFalse(success.escalated)
    }

    @Test
    fun `回执时间戳原样回传`() {
        val report = DensityBand.build(listOf(ev("a", 0, 10)), bucketWidthMs = 100, maxBuckets = 10, nowMs = 4242)
        assertEquals(4242L, (report as DensityReport.Success).recordedAtMs)
    }
}
