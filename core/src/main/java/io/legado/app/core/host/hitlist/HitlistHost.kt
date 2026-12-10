package io.legado.app.core.host.hitlist

import io.legado.app.core.host.hitlist.HitlistStats
import io.legado.app.core.host.hitlist.HitlistStatsRecorder
import io.legado.app.core.host.hitlist.ListEntry
import io.legado.app.core.host.hitlist.ListEvent
import io.legado.app.core.host.hitlist.ListHostState
import io.legado.app.core.host.hitlist.ListMark
import io.legado.app.core.host.hitlist.ListSnapshot
import io.legado.app.core.host.hitlist.ListSpan
import io.legado.app.core.host.hitlist.SegmentBound
import io.legado.app.core.host.hitlist.SegmentCount

/**
 * 命中清单归属聚合状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - 段号为负或段界 start>end，落 [ListHostState.Failed]，计 rejected；
 * - 当前段号小于 -1（-1 为未定位），落 Failed；
 * - 命中清单为空落 [ListHostState.Empty]；
 * - 每条命中按偏移归入覆盖它的段；归属不到任何段计入 unassigned，落 Degraded；
 * - 已读由已读段集合判定；按段聚合命中与已读计数；MarkRead 越界被拦截。
 */
class HitlistHost {

    private var entries: List<ListEntry> = emptyList()
    private var segmentCounts: List<SegmentCount> = emptyList()
    private var currentSegment: Int = -1
    private var snapshot: ListSnapshot = emptySnapshot()
    private var state: ListHostState = ListHostState.Empty(snapshot)
    private var lastMark: ListMark = ListMark.OK
    private var lastReason: String = ""
    private val recorder = HitlistStatsRecorder()

    /**
     * 投递一个清单事件，返回迁移后的状态。
     * 事件先计入累计统计再分流，段界校验与归属聚合收口在本层，清单层只按态取聚合快照。
     */
    fun dispatch(event: ListEvent): ListHostState {
        recorder.recordEvent()
        return when (event) {
            is ListEvent.Build -> onBuild(event.spans, event.segments, event.readSegments, event.currentSegment)
            is ListEvent.MarkRead -> onMarkRead(event.hitIndex)
            ListEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): ListHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): ListStage = when (state) {
        is ListHostState.Ready -> ListStage.Ready
        is ListHostState.Degraded -> ListStage.Degraded
        is ListHostState.Empty -> ListStage.Empty
        is ListHostState.Failed -> ListStage.Failed
    }

    /** 最近一次事件的处置标记。 */
    fun lastMark(): ListMark = lastMark

    /** 最近一次拦截原因码；正常通过为空串。 */
    fun lastReason(): String = lastReason

    /** 当前累计统计只读快照。 */
    fun stats(): HitlistStats = recorder.snapshot()

    private fun onBuild(
        spans: List<ListSpan>,
        segments: List<SegmentBound>,
        readSegments: Set<Int>,
        currentSegmentIn: Int,
    ): ListHostState {
        if (segments.any { it.segmentIndex < 0 || it.start > it.end }) {
            recorder.recordRejected()
            return fail("badSegment")
        }
        if (currentSegmentIn < -1) {
            recorder.recordRejected()
            return fail("badCurrentSegment")
        }
        currentSegment = currentSegmentIn
        if (spans.isEmpty()) {
            entries = emptyList()
            segmentCounts = emptyList()
            refresh()
            state = ListHostState.Empty(snapshot)
            lastMark = ListMark.OK
            lastReason = ""
            return state
        }
        val built = ArrayList<ListEntry>()
        var unassigned = 0
        spans.forEachIndexed { index, span ->
            val bound = segments.firstOrNull { it.start <= span.start && span.end <= it.end }
            if (bound == null) {
                unassigned++
                built.add(ListEntry(index, -1, read = false, span.start, span.end))
            } else {
                val read = bound.segmentIndex in readSegments
                built.add(ListEntry(index, bound.segmentIndex, read, span.start, span.end))
            }
        }
        entries = built
        segmentCounts = aggregate(built)
        recorder.recordBuilt()
        recorder.recordEntries(built.size)
        recorder.recordReadEntries(built.count { it.read })
        recorder.recordUnassigned(unassigned)
        refresh()
        state = if (unassigned > 0) ListHostState.Degraded(snapshot) else ListHostState.Ready(snapshot)
        lastMark = ListMark.OK
        lastReason = ""
        return state
    }

    private fun onMarkRead(hitIndex: Int): ListHostState {
        if (hitIndex < 0 || hitIndex >= entries.size) {
            recorder.recordRejected()
            lastMark = ListMark.INVALID
            lastReason = "indexOutOfRange"
            return state
        }
        entries = entries.map { entry ->
            if (entry.hitIndex == hitIndex) entry.copy(read = true) else entry
        }
        segmentCounts = aggregate(entries)
        refresh()
        lastMark = ListMark.OK
        lastReason = ""
        return state
    }

    private fun onReset(): ListHostState {
        entries = emptyList()
        segmentCounts = emptyList()
        currentSegment = -1
        refresh()
        state = ListHostState.Empty(snapshot)
        lastMark = ListMark.OK
        lastReason = ""
        return state
    }

    private fun aggregate(built: List<ListEntry>): List<SegmentCount> {
        val bySegment = LinkedHashMap<Int, Pair<Int, Int>>()
        built.forEach { entry ->
            if (entry.segmentIndex < 0) return@forEach
            val prev = bySegment[entry.segmentIndex] ?: (0 to 0)
            val readAdd = if (entry.read) 1 else 0
            bySegment[entry.segmentIndex] = (prev.first + 1) to (prev.second + readAdd)
        }
        return bySegment.entries.sortedBy { it.key }.map {
            SegmentCount(it.key, it.value.first, it.value.second)
        }
    }

    private fun refresh() {
        val readHits = entries.count { it.read }
        val unassigned = entries.count { it.segmentIndex < 0 }
        snapshot = ListSnapshot(
            entries = entries,
            segmentCounts = segmentCounts,
            currentSegment = currentSegment,
            totalHits = entries.size,
            readHits = readHits,
            unassigned = unassigned,
        )
    }

    private fun fail(reason: String): ListHostState {
        refresh()
        state = ListHostState.Failed(reason, snapshot)
        lastMark = ListMark.INVALID
        lastReason = reason
        return state
    }

    private fun emptySnapshot(): ListSnapshot = ListSnapshot(
        entries = emptyList(),
        segmentCounts = emptyList(),
        currentSegment = -1,
        totalHits = 0,
        readHits = 0,
        unassigned = 0,
    )
}
