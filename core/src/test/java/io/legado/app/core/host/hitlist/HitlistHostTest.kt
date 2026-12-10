package io.legado.app.core.host.hitlist

import io.legado.app.core.host.hitlist.HitlistHost
import io.legado.app.core.host.hitlist.HitlistStats
import io.legado.app.core.host.hitlist.ListEvent
import io.legado.app.core.host.hitlist.ListHostState
import io.legado.app.core.host.hitlist.ListMark
import io.legado.app.core.host.hitlist.ListSpan
import io.legado.app.core.host.hitlist.SegmentBound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hitlist 命中归属聚合纯 JVM 单测。
 *
 * 覆盖：段内归属、已读判定、跨段聚合计数、未归属降级、空清单、非法段界 / 段号、
 * 标记已读与越界拦截、复位与统计对账。
 */
class HitlistHostTest {

    private fun host(): HitlistHost = HitlistHost()

    private fun snap(state: ListHostState) = when (state) {
        is ListHostState.Ready -> state.snapshot
        is ListHostState.Degraded -> state.snapshot
        is ListHostState.Empty -> state.snapshot
        is ListHostState.Failed -> state.snapshot
    }

    private fun build(
        spans: List<ListSpan>,
        readSegments: Set<Int> = emptySet(),
        currentSegment: Int = 0,
    ) = ListEvent.Build(
        spans = spans,
        segments = listOf(SegmentBound(0, 0, 5), SegmentBound(1, 5, 10)),
        readSegments = readSegments,
        currentSegment = currentSegment,
    )

    // 正例①：段内命中归入对应段号。
    @Test
    fun `entry assigned to segment`() {
        val h = host()
        val state = h.dispatch(build(listOf(ListSpan(1, 3))))
        assertTrue(state is ListHostState.Ready)
        assertEquals(0, snap(state).entries[0].segmentIndex)
        assertEquals(1, snap(state).entries[0].start)
        assertEquals(3, snap(state).entries[0].end)
    }

    // 正例②：已读段内命中 read 为 true。
    @Test
    fun `entry in read segment is read`() {
        val h = host()
        val state = h.dispatch(build(listOf(ListSpan(1, 3)), readSegments = setOf(0)))
        assertTrue(snap(state).entries[0].read)
        assertEquals(1, snap(state).readHits)
    }

    // 正例③：未读段内命中 read 为 false。
    @Test
    fun `entry in unread segment is unread`() {
        val h = host()
        val state = h.dispatch(build(listOf(ListSpan(6, 8)), readSegments = setOf(0)))
        assertFalse(snap(state).entries[0].read)
        assertEquals(0, snap(state).readHits)
    }

    // 正例④：跨段命中分别归属，条目顺序与入参一致。
    @Test
    fun `entries ordered across segments`() {
        val h = host()
        val state = h.dispatch(
            build(listOf(ListSpan(1, 2), ListSpan(6, 7), ListSpan(3, 4))),
        )
        val entries = snap(state).entries
        assertEquals(0, entries[0].segmentIndex)
        assertEquals(1, entries[1].segmentIndex)
        assertEquals(0, entries[2].segmentIndex)
    }

    // 正例⑤：按段聚合命中计数与已读计数。
    @Test
    fun `segment aggregate counts`() {
        val h = host()
        val state = h.dispatch(
            build(
                spans = listOf(ListSpan(1, 2), ListSpan(3, 4), ListSpan(6, 7)),
                readSegments = setOf(0),
            ),
        )
        val counts = snap(state).segmentCounts
        assertEquals(2, counts[0].count)
        assertEquals(2, counts[0].readCount)
        assertEquals(1, counts[1].count)
        assertEquals(0, counts[1].readCount)
    }

    // 边界⑥：跨段边界的命中归属不到任何段，落 Degraded。
    @Test
    fun `crossing span unassigned degraded`() {
        val h = host()
        val state = h.dispatch(build(listOf(ListSpan(4, 6))))
        assertTrue(state is ListHostState.Degraded)
        assertEquals(1, snap(state).unassigned)
        assertEquals(-1, snap(state).entries[0].segmentIndex)
    }

    // 边界⑦：命中清单为空，落 Empty。
    @Test
    fun `empty spans is empty`() {
        val h = host()
        val state = h.dispatch(build(emptyList()))
        assertTrue(state is ListHostState.Empty)
        assertEquals(0, snap(state).totalHits)
    }

    // 非法⑧：段界 start>end，落 Failed，计 rejected。
    @Test
    fun `bad segment bound fails`() {
        val h = host()
        val event = ListEvent.Build(
            spans = listOf(ListSpan(1, 2)),
            segments = listOf(SegmentBound(0, 8, 5)),
            readSegments = emptySet(),
            currentSegment = 0,
        )
        val state = h.dispatch(event)
        assertTrue(state is ListHostState.Failed)
        assertEquals("badSegment", (state as ListHostState.Failed).reasonCode)
        assertEquals(ListMark.INVALID, h.lastMark())
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑨：段号为负，落 Failed。
    @Test
    fun `negative segment index fails`() {
        val h = host()
        val event = ListEvent.Build(
            spans = listOf(ListSpan(1, 2)),
            segments = listOf(SegmentBound(-1, 0, 5)),
            readSegments = emptySet(),
            currentSegment = 0,
        )
        val state = h.dispatch(event)
        assertTrue(state is ListHostState.Failed)
        assertEquals("badSegment", h.lastReason())
    }

    // 非法⑩：当前段号小于 -1，落 Failed。
    @Test
    fun `bad current segment fails`() {
        val h = host()
        val state = h.dispatch(build(listOf(ListSpan(1, 2)), currentSegment = -2))
        assertTrue(state is ListHostState.Failed)
        assertEquals("badCurrentSegment", (state as ListHostState.Failed).reasonCode)
    }

    // 正例⑪：MarkRead 把指定条目标记已读，段内已读计数同步。
    @Test
    fun `mark read flips entry`() {
        val h = host()
        h.dispatch(build(listOf(ListSpan(6, 7))))
        val state = h.dispatch(ListEvent.MarkRead(0))
        assertTrue(snap(state).entries[0].read)
        assertEquals(1, snap(state).readHits)
        assertEquals(1, snap(state).segmentCounts[0].readCount)
    }

    // 非法⑫：MarkRead 序号越界被拦截，状态不动。
    @Test
    fun `mark read out of range rejected`() {
        val h = host()
        h.dispatch(build(listOf(ListSpan(1, 2))))
        val state = h.dispatch(ListEvent.MarkRead(9))
        assertEquals(ListMark.INVALID, h.lastMark())
        assertEquals("indexOutOfRange", h.lastReason())
        assertEquals(1L, h.stats().rejected)
        assertTrue(state is ListHostState.Ready)
    }

    // 边界⑬：当前段号原样回显；-1 表示未定位。
    @Test
    fun `current segment echoed`() {
        val h = host()
        val state = h.dispatch(build(listOf(ListSpan(1, 2)), currentSegment = 1))
        assertEquals(1, snap(state).currentSegment)
    }

    // 对账⑭：Reset 回到空态；统计快照键名固定；Empty 基线与实测不同对象。
    @Test
    fun `reset and stats snapshot keys`() {
        val h = host()
        h.dispatch(build(listOf(ListSpan(1, 2))))
        h.dispatch(ListEvent.Reset)
        assertTrue(h.state() is ListHostState.Empty)
        val stats: HitlistStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "built", "entries", "readEntries", "unassigned"),
            stats.snapshot().keys,
        )
        assertFalse(HitlistStats.Empty === stats)
        assertEquals(0, HitlistStats.Empty.snapshot()["entries"])
    }

    // 对账 · 显式状态枚举回查：初始空闲、归属齐备 Ready、坏段界 Failed。
    @Test
    fun `stage reflects empty ready and failed`() {
        val h = host()
        assertEquals(ListStage.Empty, h.stage())
        h.dispatch(build(listOf(ListSpan(1, 2))))
        assertEquals(ListStage.Ready, h.stage())
        h.dispatch(
            ListEvent.Build(
                spans = listOf(ListSpan(1, 2)),
                segments = listOf(SegmentBound(0, 8, 5)),
                readSegments = emptySet(),
                currentSegment = 0,
            )
        )
        assertEquals(ListStage.Failed, h.stage())
    }

    // 对账 · 复位不清累计：事件数、重建轮次与条目数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.dispatch(build(listOf(ListSpan(1, 2))))
        h.dispatch(ListEvent.Reset)
        assertEquals(2L, h.stats().events)
        assertEquals(1L, h.stats().built)
        assertEquals(1L, h.stats().entries)
        assertTrue(h.state() is ListHostState.Empty)
    }
}
