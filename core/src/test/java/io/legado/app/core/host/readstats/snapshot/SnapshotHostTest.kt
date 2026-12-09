package io.legado.app.core.host.readstats.snapshot

import io.legado.app.core.host.readstats.session.ReadingSegment
import io.legado.app.core.host.readstats.session.SegmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 快照聚合 Host 测试：核对分钟/章节/速度口径，覆盖空记录、零时长、非法记录、极端值与确定性。
 * 为什么每个用例先断言快照类型再断言数值：归类错了，聚合数值再准也算漂移。
 */
class SnapshotHostTest {

    private val host = SnapshotHost()
    private val stats = SnapshotStats()
    private val nowMs = 1_700_000_000_000L

    /** 构造一段阅读记录：净时长与字数直接给定，便于逐段核对聚合口径。 */
    private fun segment(order: Int, netMs: Long, chars: Int, chapter: Int): ReadingSegment =
        ReadingSegment(
            order = order,
            startMs = nowMs,
            endMs = nowMs + netMs,
            netMs = netMs,
            charsRead = chars,
            chapterIndex = chapter,
            kind = SegmentKind.Continuous,
        )

    /** 正常快照：两段共 1 分钟、300 字、跨 2 章，速度 300 字/分。 */
    @Test
    fun `正常快照聚合`() {
        val segments = listOf(
            segment(0, 30_000L, 120, 0),
            segment(1, 30_000L, 180, 1),
        )
        val result = host.snapshot(segments, nowMs)
        assertTrue(result is SnapshotResult.ReadySnapshot)
        val ready = result as SnapshotResult.ReadySnapshot
        assertEquals(1.0, ready.totalMinutes, 1e-9)
        assertEquals(2, ready.chapterCount)
        assertEquals(300, ready.totalChars)
        assertEquals(300.0, ready.charsPerMin, 1e-9)
        assertEquals(2, ready.segmentCount)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 同章去重：两段都在第 0 章，章节数只计 1。 */
    @Test
    fun `章节按章号去重`() {
        val segments = listOf(
            segment(0, 60_000L, 100, 0),
            segment(1, 60_000L, 100, 0),
        )
        val result = host.snapshot(segments, nowMs)
        assertEquals(1, (result as SnapshotResult.ReadySnapshot).chapterCount)
    }

    /** 空记录边界：空列表归 EmptySnapshot，不抛异常。 */
    @Test
    fun `空记录兜底`() {
        val result = host.snapshot(emptyList(), nowMs)
        assertTrue(result is SnapshotResult.EmptySnapshot)
        assertEquals(0, (result as SnapshotResult.EmptySnapshot).segmentCount)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 零时长边界：有记录但净时长全零，归 ZeroDurationSnapshot，速度记 0。 */
    @Test
    fun `零时长兜底`() {
        val segments = listOf(segment(0, 0L, 100, 0))
        val result = host.snapshot(segments, nowMs)
        assertTrue(result is SnapshotResult.ZeroDurationSnapshot)
        assertEquals(100, (result as SnapshotResult.ZeroDurationSnapshot).totalChars)
        assertEquals(0.0, host.speedOf(result), 1e-9)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 非法记录边界：负时长或负字数归 InvalidSnapshot。 */
    @Test
    fun `非法记录兜底`() {
        val segments = listOf(segment(0, -1L, 50, 0))
        val result = host.snapshot(segments, nowMs)
        assertTrue(result is SnapshotResult.InvalidSnapshot)
        assertEquals(0.0, host.minutesOf(result), 1e-9)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 极端数值：超大时长与字数聚合不崩，速度口径保持一致。 */
    @Test
    fun `极端入参不抛异常`() {
        val segments = listOf(
            segment(0, Long.MAX_VALUE / 1000, Int.MAX_VALUE, 0),
        )
        val result = host.snapshot(segments, nowMs)
        assertTrue(result is SnapshotResult.ReadySnapshot)
        val ready = result as SnapshotResult.ReadySnapshot
        assertTrue(ready.totalMinutes > 0.0)
        assertTrue(ready.charsPerMin >= 0.0)
    }

    /** 确定性：同一串段两次聚合结果相等。 */
    @Test
    fun `重复聚合结果一致`() {
        val segments = listOf(segment(0, 60_000L, 150, 0))
        val first = host.snapshot(segments, nowMs)
        val second = host.snapshot(segments, nowMs)
        assertEquals(first, second)
    }

    /** 批次统计：类型计数与平均速度口径正确。 */
    @Test
    fun `批次汇总统计`() {
        val results = listOf(
            host.snapshot(listOf(segment(0, 60_000L, 300, 0)), nowMs),
            host.snapshot(emptyList(), nowMs),
            host.snapshot(listOf(segment(0, 0L, 80, 0)), nowMs),
            host.snapshot(listOf(segment(0, -1L, 10, 0)), nowMs),
        )
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(1, summary.ready)
        assertEquals(1, summary.empty)
        assertEquals(1, summary.zeroDuration)
        assertEquals(1, summary.invalid)
        assertEquals(300.0, summary.averageCharsPerMin, 1e-9)
    }

    /** 空批次统计：零值兜底，不除零。 */
    @Test
    fun `空批次统计`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.readyRate, 1e-9)
        assertFalse(stats.hasAnyInvalid(emptyList()))
    }
}
