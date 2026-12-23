package io.legado.app.core.host.statsheet.agg

import io.legado.app.core.host.statsheet.window.StatsWindow
import io.legado.app.core.host.statsheet.window.WindowSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 折叠归桶层单测：增量叠加、归桶求和、快照升序、越窗拦截与三道守恒校验（纯 JVM，只用 org.junit）。
 *
 * 纯度回源：时刻全部由入参携带，测试固定 epoch，不依赖系统钟；每条用例标注红点。
 */
class AggregatorTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val splitter = WindowSplitter(zone)

    private fun epoch(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    private fun dayBucket(startDay: Int, delta: ReadingDelta): DeltaBucket =
        DeltaBucket(splitter.containing(epoch(2026, 12, startDay), StatsWindow.Type.DAY), delta)

    @Test
    fun `零增量判定与三度量叠加`() {
        // 红点：零值判据漏项，或 plus 未逐项相加，本用例红。
        assertTrue(ReadingDelta.zero().isZero())
        val sum = ReadingDelta(2, 3000L, 1) + ReadingDelta(3, 2000L, 2)
        assertEquals(5, sum.chars)
        assertEquals(5000L, sum.durationMs)
        assertEquals(3, sum.pageTurns)
        assertFalse(sum.isZero())
    }

    @Test
    fun `同窗两笔折叠归一桶并求和`() {
        // 红点：同窗两笔拆成两桶，或三项度量未累加，本用例红。
        val aggregator = Aggregator(splitter, StatsWindow.Type.DAY)
        aggregator.record(epoch(2026, 12, 6, 9, 0), 120, 180_000L, 3)
        aggregator.record(epoch(2026, 12, 6, 10, 0), 80, 120_000L, 2)
        val snapshot = aggregator.snapshot()
        assertEquals(1, snapshot.size)
        assertEquals(200, snapshot[0].delta.chars)
        assertEquals(300_000L, snapshot[0].delta.durationMs)
        assertEquals(5, snapshot[0].delta.pageTurns)
    }

    @Test
    fun `跨日两桶且快照按起点升序`() {
        // 红点：快照未按窗首升序，或跨日未分桶，本用例红。
        val aggregator = Aggregator(splitter, StatsWindow.Type.DAY)
        aggregator.record(epoch(2026, 12, 8), 10, 1_000L, 1)
        aggregator.record(epoch(2026, 12, 6), 20, 2_000L, 2)
        val snapshot = aggregator.snapshot()
        assertEquals(2, snapshot.size)
        assertEquals(epoch(2026, 12, 6), snapshot[0].window.startMs)
        assertEquals(epoch(2026, 12, 8), snapshot[1].window.startMs)
    }

    @Test
    fun `越窗记录抛非法参数不静默丢弃`() {
        // 红点：越窗事件被挂到别桶或静默吞掉，本用例红。
        val bucket = dayBucket(6, ReadingDelta.zero())
        assertThrows(IllegalArgumentException::class.java) {
            bucket.record(epoch(2026, 12, 7), ReadingDelta(1, 1L, 1))
        }
    }

    @Test
    fun `总量守恒匹配通过不匹配判红`() {
        // 红点：漏桶 / 重复折叠仍判通过，本用例红。
        val snapshot = listOf(dayBucket(6, ReadingDelta(10, 1_000L, 2)))
        assertTrue(AggregateCheck.sumsConserved(snapshot, ReadingDelta(10, 1_000L, 2)))
        assertFalse(AggregateCheck.sumsConserved(snapshot, ReadingDelta(11, 1_000L, 2)))
    }

    @Test
    fun `单桶非负校验负增量判红`() {
        // 红点：回读错算成负增量仍放行，本用例红。
        val ok = listOf(dayBucket(6, ReadingDelta(10, 1_000L, 2)))
        assertTrue(AggregateCheck.monotonicNotDecreasing(ok))
        val bad = listOf(dayBucket(6, ReadingDelta(-1, 1_000L, 2)))
        assertFalse(AggregateCheck.monotonicNotDecreasing(bad))
    }

    @Test
    fun `跨窗不重置空表通过负累计拖穿判红`() {
        // 红点：跨窗累计被负增量拖回零以下仍放行，本用例红。
        assertTrue(AggregateCheck.noResetAcrossWindows(emptyList()))
        val dragged = listOf(
            dayBucket(6, ReadingDelta(10, 1_000L, 1)),
            dayBucket(7, ReadingDelta(-20, 0L, 0)),
        )
        assertFalse(AggregateCheck.noResetAcrossWindows(dragged))
    }

    @Test
    fun `空快照三道闸全部通过`() {
        // 红点：空态被任一闸判红，本用例红。
        assertTrue(AggregateCheck.sumsConserved(emptyList(), ReadingDelta.zero()))
        assertTrue(AggregateCheck.monotonicNotDecreasing(emptyList()))
        assertTrue(AggregateCheck.noResetAcrossWindows(emptyList()))
    }
}
