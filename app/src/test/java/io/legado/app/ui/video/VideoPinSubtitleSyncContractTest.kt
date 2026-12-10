package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB211 · 字幕时序对齐（SubtitleSyncState / SubtitleSynchronizer）决策表回归 pin 测试。
 *
 * 本件只钉既有行为，不引入新语义：每条断言注释标注被 pin 的源码文件与行号；只用公开签名
 * （[SubtitleSynchronizer.initial] / [SubtitleSynchronizer.reduce] 与公开状态、原因码、动作、策略常量），
 * 不反射私有成员、不新增 API。纯 JVM，不引平台 / androidx / 阅读页包类型。
 * 偏移上限沿用既有实现，不新增口径。
 *
 * 覆盖口径：初始态、偏移上限常量、命中主路径、半开区间边界、偏移临界值接受 / 超限拒绝保留旧偏移、
 * 负起始 / 零时长 / 空文本键 / 完全重合四条拒绝分支、冻结态拒偏移与复位、失败态保留段表与偏移、重复查询幂等。
 */
class VideoPinSubtitleSyncContractTest {

    private val sync = SubtitleSynchronizer

    private fun cue(start: Long, end: Long, key: String) = SubtitleCue(start, end, key)

    /** 加载段表后返回进入 Adjusting 的状态；夹具段表默认合法。 */
    private fun load(vararg cues: SubtitleCue): SubtitleSyncState =
        sync.reduce(sync.initial(), SubtitleSyncEvent.CuesLoaded(cues.toList())).next

    @Test
    fun `initialState_noSubtitleEmptyCuesZeroOffset`() {
        // pin: SubtitleSynchronizer.kt:19-20 初始态为无字幕、空段表、偏移 0。
        val initial = sync.initial()

        assertTrue(initial is SubtitleSyncState.NoSubtitle)
        assertEquals(0L, initial.offsetMs)
        assertTrue(initial.cues.isEmpty())
    }

    @Test
    fun `policyConstant_offsetLimitPinnedToExistingValue`() {
        // pin: SubtitleSyncState.kt:27 整体偏移允许上限（绝对值）= 500ms；沿用既有实现，不新增口径。
        assertEquals(500L, SubtitleSyncPolicy.MAX_OFFSET_MS)
    }

    @Test
    fun `mainPath_queryWithinCue_alignedAndShowCue`() {
        // pin: SubtitleSynchronizer.kt:95 取命中段；:100 落 Aligned；:102-103 命中出 ShowCue 动作。
        val state = load(cue(1_000L, 3_000L, "a"))
        val result = sync.reduce(state, SubtitleSyncEvent.Query(1_500L))

        val aligned = result.next as SubtitleSyncState.Aligned
        assertEquals("a", aligned.cue.textKey)
        assertEquals(SyncAction.ShowCue(cue(1_000L, 3_000L, "a")), result.action)
    }

    @Test
    fun `halfOpenBoundary_startInclusive_endExclusive`() {
        // pin: SubtitleSynchronizer.kt:206-210 半开区间 [start+offset, end+offset)：起点含、终点不含。
        val state = load(cue(1_000L, 3_000L, "a"))

        val atStart = sync.reduce(state, SubtitleSyncEvent.Query(1_000L))
        assertTrue(atStart.next is SubtitleSyncState.Aligned)

        val atEnd = sync.reduce(state, SubtitleSyncEvent.Query(3_000L))
        assertTrue(atEnd.next is SubtitleSyncState.NoSubtitle)
    }

    @Test
    fun `offsetAtExactPositiveAndNegativeLimit_isAccepted`() {
        // pin: SubtitleSynchronizer.kt:119-120 阈值判断为 abs(offset) > limit 才拒绝，临界值含端点接受。
        val state = load(cue(1_000L, 3_000L, "a"))

        val positive = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(SubtitleSyncPolicy.MAX_OFFSET_MS))
        assertTrue(positive.next is SubtitleSyncState.Adjusting)
        assertEquals(
            SubtitleSyncPolicy.MAX_OFFSET_MS,
            (positive.next as SubtitleSyncState.Adjusting).offsetMs,
        )

        val negative = sync.reduce(
            state,
            SubtitleSyncEvent.ApplyOffset(-SubtitleSyncPolicy.MAX_OFFSET_MS),
        )
        assertTrue(negative.next is SubtitleSyncState.Adjusting)
        assertEquals(
            -SubtitleSyncPolicy.MAX_OFFSET_MS,
            (negative.next as SubtitleSyncState.Adjusting).offsetMs,
        )
    }

    @Test
    fun `offsetBeyondLimit_rejectedKeepsPriorOffset`() {
        // pin: SubtitleSynchronizer.kt:121-124 超限落 OutOfBounds，既有偏移与段表原样保留。
        val state = load(cue(1_000L, 3_000L, "a"))
        val adjusted = sync.reduce(state, SubtitleSyncEvent.ApplyOffset(120L)).next
        val rejected = sync.reduce(adjusted, SubtitleSyncEvent.ApplyOffset(-900L))

        val outOfBounds = rejected.next as SubtitleSyncState.OutOfBounds
        val reason = outOfBounds.reason as SyncRejectReason.OffsetOutOfBounds
        assertEquals(-900L, reason.attemptedOffsetMs)
        assertEquals(SubtitleSyncPolicy.MAX_OFFSET_MS, reason.limitMs)
        assertEquals(120L, outOfBounds.offsetMs)
        assertTrue(rejected.action is SyncAction.Rejected)
    }

    @Test
    fun `reject_negativeStartTime_outOfBounds`() {
        // pin: SubtitleSynchronizer.kt:159-163 段起始为负 → NegativeTime。
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(-500L, 1_000L, "x"))),
        )

        assertTrue(result.next is SubtitleSyncState.OutOfBounds)
        assertTrue(
            (result.next as SubtitleSyncState.OutOfBounds).reason is SyncRejectReason.NegativeTime
        )
    }

    @Test
    fun `reject_zeroDurationCue_outOfBounds`() {
        // pin: SubtitleSynchronizer.kt:164-168 段时长非正（endMs <= startMs）→ ZeroDuration。
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(1_000L, 1_000L, "x"))),
        )

        val rejected = result.next as SubtitleSyncState.OutOfBounds
        assertTrue(rejected.reason is SyncRejectReason.ZeroDuration)
    }

    @Test
    fun `reject_blankTextKey_trackFailure`() {
        // pin: SubtitleSynchronizer.kt:169-171 文本键为空 → TrackFailure。
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(1_000L, 2_000L, "   "))),
        )

        val rejected = result.next as SubtitleSyncState.OutOfBounds
        assertTrue(rejected.reason is SyncRejectReason.TrackFailure)
    }

    @Test
    fun `reject_duplicateIdenticalInterval_overlapRejected`() {
        // pin: SubtitleSynchronizer.kt:179-188 同起同止多段 → OverlapConflict，落 OverlapRejected。
        val result = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(
                listOf(cue(1_000L, 3_000L, "x"), cue(1_000L, 3_000L, "y")),
            ),
        )

        assertTrue(result.next is SubtitleSyncState.OverlapRejected)
        assertTrue(
            (result.next as SubtitleSyncState.OverlapRejected).reason is SyncRejectReason.OverlapConflict
        )
    }

    @Test
    fun `frozenState_rejectsOffsetAndResetWhileKept`() {
        // pin: SubtitleSynchronizer.kt:213-218 冻结态；:115-118 冻结态拒偏移；:135-138 冻结态拒复位。
        val bad = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.CuesLoaded(listOf(cue(-500L, 1_000L, "x"))),
        ).next
        val rejectedOffset = sync.reduce(bad, SubtitleSyncEvent.ApplyOffset(100L))
        assertEquals(bad, rejectedOffset.next)
        assertTrue(rejectedOffset.action is SyncAction.Rejected)

        val failed = sync.reduce(
            sync.initial(),
            SubtitleSyncEvent.Fail(SyncRejectReason.TrackFailure("corrupt")),
        ).next
        val resetOnFailed = sync.reduce(failed, SubtitleSyncEvent.ResetOffset)
        assertEquals(failed, resetOnFailed.next)
        assertTrue(resetOnFailed.action is SyncAction.Rejected)
    }

    @Test
    fun `failEvent_preservesPriorCuesAndOffset`() {
        // pin: SubtitleSynchronizer.kt:152 失败态保留触发前段表与偏移。
        val loaded = load(cue(1_000L, 3_000L, "a"))
        val adjusted = sync.reduce(loaded, SubtitleSyncEvent.ApplyOffset(120L)).next
        val failed = sync.reduce(
            adjusted,
            SubtitleSyncEvent.Fail(SyncRejectReason.TrackFailure("unavailable")),
        ).next as SubtitleSyncState.Failed

        assertEquals(1, failed.cues.size)
        assertEquals(120L, failed.offsetMs)
    }

    @Test
    fun `idempotent_repeatedSameQueryYieldsEqualResult`() {
        // pin: SubtitleSynchronizer.kt:95-101 同一位置重复查询结果幂等。
        val state = load(cue(1_000L, 3_000L, "a"))
        val first = sync.reduce(state, SubtitleSyncEvent.Query(1_500L))
        val second = sync.reduce(first.next, SubtitleSyncEvent.Query(1_500L))

        assertEquals(first.next, second.next)
        assertEquals(first.action, second.action)
    }
}
