package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕时序对齐状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器 / 解析器类型）。
 *
 * 覆盖口径：命中单段、段落间隙无字幕、部分重叠取起始最早、跨段相接归属后段、偏移内校正、偏移恰好上限
 *  accepted、偏移超限拒绝、负起始时间拒绝、零时长拒绝、空段表、位置越尾、负位置查询、重复查询幂等、
 *  恰好起点命中、恰好终点出段、完全重合重叠拒绝、偏移复位、失败态、冻结态拒后续查询、同起点文本键决胜、
 *  偏移后间隙。断言全部针对真实归并结果。
 */
class SubtitleSynchronizerTest {

    private val sync = SubtitleSynchronizer

    private fun cue(start: Long, end: Long, key: String) = SubtitleCue(start, end, key)

    /** 加载段表后返回进入 Adjusting 的状态；夹具段表默认合法。 */
    private fun load(vararg cues: SubtitleCue): SubtitleSyncState =
        sync.reduce(sync.initial(), SubtitleSyncEvent.CuesLoaded(cues.toList())).next

    @Test
    fun `queryWithinSingleCue_alignedWithThatCue`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(1_500L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("a", aligned.cue.textKey)
        assertEquals(1_500L, aligned.positionMs)
        assertEquals(SyncAction.ShowCue(cue(1_000L, 3_000L, "a")), result.action)
    }

    @Test
    fun `queryInGapBetweenCues_returnsNoSubtitle`() {
        val state = load(cue(1_000L, 3_000L, "a"), cue(6_000L, 8_000L, "c"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(4_500L))
        assertTrue(result.next is SubtitleSyncState.NoSubtitle)
        assertEquals(SyncAction.Keep, result.action)
    }

    @Test
    fun `overlappingSegments_pickEarlierStart`() {
        val earlier = cue(2_000L, 4_000L, "d")
        val later = cue(2_500L, 3_500L, "e")
        val state = load(earlier, later)
        val result = sync.reduce(state, SubtitleSyncEvent.Query(3_000L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("d", aligned.cue.textKey)
    }

    @Test
    fun `adjacentSegments_boundaryBelongsToNext`() {
        val first = cue(1_000L, 3_000L, "a")
        val second = cue(3_000L, 5_000L, "b")
        val state = load(first, second)
        val result = sync.reduce(state, SubtitleSyncEvent.Query(3_000L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("b", aligned.cue.textKey)
    }

    @Test
    fun `offsetWithinLimit_adjustingCarriesOffsetThenQueryMatchesShiftedCue`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val adjusted = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(200L)).next
        assertEquals(200L, (adjusted as SubtitleSyncState.Adjusting).offsetMs)
        val result = sync.reduce(adjusted, SubtitleSyncEvent.Query(1_200L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("a", aligned.cue.textKey)
        assertEquals(200L, aligned.offsetMs)
    }

    @Test
    fun `offsetBeyondLimit_rejectedKeepsPriorOffset`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(600L))
        val rejected = result.next as SubtitleSyncState.OutOfBounds
        val reason = rejected.reason as SyncRejectReason.OffsetOutOfBounds
        assertEquals(600L, reason.attemptedOffsetMs)
        assertEquals(SubtitleSyncPolicy.MAX_OFFSET_MS, reason.limitMs)
        assertEquals(0L, rejected.offsetMs)
        assertTrue(result.action is SyncAction.Rejected)
    }

    @Test
    fun `negativeCueStart_rejectedOutOfBounds`() {
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(-500L, 1_000L, "x"))),
        )
        assertTrue(result.next is SubtitleSyncState.OutOfBounds)
        assertTrue((result.next as SubtitleSyncState.OutOfBounds).reason is SyncRejectReason.NegativeTime)
    }

    @Test
    fun `zeroDurationCue_rejectedOutOfBounds`() {
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(1_000L, 1_000L, "x"))),
        )
        val rejected = result.next as SubtitleSyncState.OutOfBounds
        assertTrue(rejected.reason is SyncRejectReason.ZeroDuration)
    }

    @Test
    fun `emptyCueList_returnsNoSubtitle`() {
        val result = sync.reduce(sync.initial(), SubtitleSyncEvent.CuesLoaded(emptyList()))
        assertTrue(result.next is SubtitleSyncState.NoSubtitle)
        assertTrue(result.next.cues.isEmpty())
        assertEquals(SyncAction.Keep, result.action)
    }

    @Test
    fun `positionBeyondTail_rejectedOutOfBounds`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(5_000L))
        val rejected = result.next as SubtitleSyncState.OutOfBounds
        val reason = rejected.reason as SyncRejectReason.PositionOutOfBounds
        assertEquals(5_000L, reason.positionMs)
    }

    @Test
    fun `repeatedSameQuery_isIdempotent`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val first = sync.reduce(state, SubtitleSyncEvent.Query(1_500L))
        val second = sync.reduce(first.next, SubtitleSyncEvent.Query(1_500L))
        assertEquals(first.next, second.next)
        assertEquals(first.action, second.action)
    }

    @Test
    fun `positionExactlyAtStart_matchesCue`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(1_000L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("a", aligned.cue.textKey)
    }

    @Test
    fun `positionExactlyAtEnd_leavesCueIntoGap`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(3_000L))
        assertTrue(result.next is SubtitleSyncState.NoSubtitle)
    }

    @Test
    fun `duplicateIdenticalInterval_overlapRejected`() {
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(
                listOf(cue(1_000L, 3_000L, "x"), cue(1_000L, 3_000L, "y")),
            ),
        )
        assertTrue(result.next is SubtitleSyncState.OverlapRejected)
        assertTrue((result.next as SubtitleSyncState.OverlapRejected).reason is SyncRejectReason.OverlapConflict)
    }

    @Test
    fun `negativePositionQuery_rejectedOutOfBounds`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(-100L))
        val rejected = result.next as SubtitleSyncState.OutOfBounds
        val reason = rejected.reason as SyncRejectReason.PositionOutOfBounds
        assertEquals(-100L, reason.positionMs)
    }

    @Test
    fun `resetOffset_restoresZero`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val adjusted = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(200L)).next
        val reset = sync.reduce(adjusted, SubtitleSyncEvent.ResetOffset).next
        assertEquals(0L, (reset as SubtitleSyncState.Adjusting).offsetMs)
    }

    @Test
    fun `failEvent_entersFailedStateWithReason`() {
        val reason = SyncRejectReason.TrackFailure("empty body")
        val result = sync.reduce(sync.initial(), SubtitleSyncEvent.Fail(reason))
        val failed = result.next as SubtitleSyncState.Failed
        assertEquals(reason, failed.reason)
    }

    @Test
    fun `frozenState_rejectsFurtherQueryKeepsState`() {
        val rejected = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(1_000L, 1_000L, "x"))),
        ).next
        val result = sync.reduce(rejected, SubtitleSyncEvent.Query(1_500L))
        assertEquals(rejected, result.next)
        assertTrue(result.action is SyncAction.Rejected)
    }

    @Test
    fun `offsetAtExactPositiveLimit_isAccepted`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(SubtitleSyncPolicy.MAX_OFFSET_MS))
        assertTrue(result.next is SubtitleSyncState.Adjusting)
        assertEquals(SubtitleSyncPolicy.MAX_OFFSET_MS, (result.next as SubtitleSyncState.Adjusting).offsetMs)
    }

    @Test
    fun `offsetAtExactNegativeLimit_isAccepted`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(-SubtitleSyncPolicy.MAX_OFFSET_MS))
        assertTrue(result.next is SubtitleSyncState.Adjusting)
        assertEquals(-SubtitleSyncPolicy.MAX_OFFSET_MS, (result.next as SubtitleSyncState.Adjusting).offsetMs)
    }

    @Test
    fun `sameStartDifferentEnd_tieBrokenByTextKey`() {
        val state = load(cue(1_000L, 3_000L, "b"), cue(1_000L, 2_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(1_500L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("a", aligned.cue.textKey)
    }

    @Test
    fun `blankTextKey_rejectedTrackFailure`() {
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(1_000L, 2_000L, "   "))),
        )
        val rejected = result.next as SubtitleSyncState.OutOfBounds
        assertTrue(rejected.reason is SyncRejectReason.TrackFailure)
    }

    @Test
    fun `reloadAfterFailure_recoversToAdjusting`() {
        val failed = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.Fail(SyncRejectReason.TrackFailure("corrupt")),
        ).next
        val recovered = sync.reduce(
            failed,
            SubtitleSyncEvent.CuesLoaded(listOf(cue(1_000L, 3_000L, "a"))),
        ).next
        assertTrue(recovered is SubtitleSyncState.Adjusting)
        assertEquals(1, recovered.cues.size)
    }

    @Test
    fun `reloadReplacesPreviousCues`() {
        val first = load(cue(1_000L, 3_000L, "a"))
        val second = sync.reduce(
            first,
            SubtitleSyncEvent.CuesLoaded(listOf(cue(4_000L, 6_000L, "b"))),
        ).next
        assertEquals("b", second.cues.first().textKey)
    }

    @Test
    fun `overlapNonSharedRegion_resolvesToOwnCue`() {
        val earlier = cue(2_000L, 4_000L, "d")
        val later = cue(2_500L, 3_500L, "e")
        val state = load(earlier, later)
        val result = sync.reduce(state, SubtitleSyncEvent.Query(2_200L))
        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("d", aligned.cue.textKey)
    }

    @Test
    fun `rejectedOffset_doesNotChangePriorAdjustingOffset`() {
        val state = load(cue(1_000L, 3_000L, "a"))
        val adjusted = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(120L)).next
        val rejected = sync.reduce(adjusted, SubtitleSyncEvent.ApplyOffset(-900L)).next
        val outOfBounds = rejected as SubtitleSyncState.OutOfBounds
        assertEquals(120L, outOfBounds.offsetMs)
    }

    @Test
    fun `applyOffsetFromNoSubtitleState_carriesOffset`() {
        // 间隙查询落 NoSubtitle；非冻结态 ApplyOffset 在阈值内生效，偏移原样带入 Adjusting。
        val state = load(cue(1_000L, 3_000L, "a"), cue(6_000L, 8_000L, "c"))
        val gap = sync.reduce(state, SubtitleSyncEvent.Query(4_500L)).next
        val adjusted = sync.reduce(gap, SubtitleSyncEvent.ApplyOffset(80L)).next
        assertEquals(80L, (adjusted as SubtitleSyncState.Adjusting).offsetMs)
    }

    @Test
    fun `offsetFromOutOfBoundsState_isRejectedFrozen`() {
        // 查询晚于末段落入 OutOfBounds 冻结态；冻结态挡住后续偏移校正，状态原样保留。
        val state = load(cue(1_000L, 3_000L, "a"))
        val beyond = sync.reduce(state, SubtitleSyncEvent.Query(4_500L)).next
        val rejected = sync.reduce(beyond, SubtitleSyncEvent.ApplyOffset(80L)).next
        val outOfBounds = rejected as SubtitleSyncState.OutOfBounds
        assertTrue(outOfBounds.reason is SyncRejectReason.PositionOutOfBounds)
        assertEquals(0L, outOfBounds.offsetMs)
    }

    @Test
    fun `negativeOffset_shiftsCuesEarlier_queryInShiftedGapReturnsNoSubtitle`() {
        val state = load(cue(1_000L, 3_000L, "a"), cue(4_000L, 6_000L, "b"))
        val adjusted = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(-500L)).next
        val result = sync.reduce(adjusted, SubtitleSyncEvent.Query(3_000L))
        assertTrue(result.next is SubtitleSyncState.NoSubtitle)
    }
}
