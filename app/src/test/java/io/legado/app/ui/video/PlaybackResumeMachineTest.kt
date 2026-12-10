package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放进度与续播恢复状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：首次就绪无续播 / 有续播 / 越界钳制 / 负值钳零 / 节流间隔与位移双闸门 / 出错保留进度 /
 * 重复恢复幂等 / 暂停恢复继续 / 已结束重播 / 时长未知延迟裁决 / 零时长 / 非法迁移拦截 / 缓冲进出 /
 * 显式暂停落盘 / 出错重试 / 可续播标记两档 / 未知时长不可续播 / 原因码保留。断言全部针对真实归并结果。
 */
class PlaybackResumeMachineTest {

    private val machine = PlaybackResumeMachine

    private fun playing(
        position: Long,
        saved: Long,
        lastSavedAt: Long,
        duration: Long? = 60_000L,
    ) = PlaybackResumeState.Playing(position, saved, lastSavedAt, duration)

    @Test
    fun `sourceReadyWithoutResume_startsFromZero`() {
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = null),
        )
        assertEquals(PlaybackResumeState.Ready(0L, 60_000L), result.next)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `sourceReadyWithResume_restoresStoredPosition`() {
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = 12_000L),
        )
        assertEquals(PlaybackResumeState.Ready(12_000L, 60_000L), result.next)
    }

    @Test
    fun `resumeBeyondDuration_isClampedToTail`() {
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = 999_999L),
        )
        assertEquals(PlaybackResumeState.Ready(59_999L, 60_000L), result.next)
    }

    @Test
    fun `negativeResume_isClampedToZero`() {
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = -500L),
        )
        assertEquals(PlaybackResumeState.Ready(0L, 60_000L), result.next)
    }

    @Test
    fun `tickWithinSaveInterval_doesNotSave`() {
        val state = playing(position = 10_000L, saved = 0L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.PositionTick(10_000L, atTimeMs = 500L))
        val next = result.next as PlaybackResumeState.Playing
        assertEquals(0L, next.savedPositionMs)
        assertEquals(10_000L, next.positionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `tickAfterIntervalAndDisplacement_savesPosition`() {
        val state = playing(position = 0L, saved = 0L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.PositionTick(10_000L, atTimeMs = 2_000L))
        val next = result.next as PlaybackResumeState.Playing
        assertEquals(10_000L, next.savedPositionMs)
        assertEquals(10_000L, next.lastSavedAtMs)
        assertEquals(ResumeAction.SavePosition(10_000L), result.action)
    }

    @Test
    fun `tickDisplacementBelowThreshold_doesNotSave`() {
        val state = playing(position = 0L, saved = 0L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.PositionTick(2_000L, atTimeMs = 5_000L))
        val next = result.next as PlaybackResumeState.Playing
        assertEquals(0L, next.savedPositionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `failureKeepsProgress_positionAndSavedRetained`() {
        val state = playing(position = 12_000L, saved = 12_000L, lastSavedAt = 1_000L)
        val result = machine.reduce(
            state,
            PlaybackResumeEvent.Fail(PlaybackErrorReason.NetworkFailure("timeout")),
        )
        val failed = result.next as PlaybackResumeState.Failed
        assertEquals(12_000L, failed.positionMs)
        assertEquals(12_000L, failed.savedPositionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `repeatedReadySamePosition_isIdempotent`() {
        val ready = PlaybackResumeState.Ready(12_000L, 60_000L)
        val result = machine.reduce(
            ready,
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = 12_000L),
        )
        assertEquals(ready, result.next)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `pausedThenPlay_resumesRetainedPosition`() {
        val paused = PlaybackResumeState.Paused(8_000L, 8_000L, 1_000L, 60_000L)
        val result = machine.reduce(paused, PlaybackResumeEvent.Play)
        val playing = result.next as PlaybackResumeState.Playing
        assertEquals(8_000L, playing.positionMs)
        assertEquals(8_000L, playing.savedPositionMs)
    }

    @Test
    fun `completedThenReplay_restartsFromZero`() {
        val completed = PlaybackResumeState.Completed(resumable = false, endPositionMs = 59_999L, durationMs = 60_000L)
        val result = machine.reduce(completed, PlaybackResumeEvent.Replay)
        assertEquals(PlaybackResumeState.Ready(0L, 60_000L), result.next)
    }

    @Test
    fun `unknownDuration_resumeDeferredUntilDurationKnown`() {
        val ready = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = null, storedResumeMs = 12_000L),
        ).next as PlaybackResumeState.Ready
        assertEquals(12_000L, ready.resumePositionMs)
        assertEquals(null, ready.durationMs)
        val afterKnown = machine.reduce(ready, PlaybackResumeEvent.DurationKnown(60_000L))
        assertEquals(PlaybackResumeState.Ready(12_000L, 60_000L), afterKnown.next)
    }

    @Test
    fun `unknownDurationOverboundResume_clampedWhenDurationKnown`() {
        val ready = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = null, storedResumeMs = 999_999L),
        ).next as PlaybackResumeState.Ready
        assertEquals(999_999L, ready.resumePositionMs)
        val afterKnown = machine.reduce(ready, PlaybackResumeEvent.DurationKnown(60_000L))
        assertEquals(PlaybackResumeState.Ready(59_999L, 60_000L), afterKnown.next)
    }

    @Test
    fun `zeroDuration_resumeClampedToZero`() {
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 0L, storedResumeMs = 12_345L),
        )
        assertEquals(PlaybackResumeState.Ready(0L, 0L), result.next)
    }

    @Test
    fun `notStartedReceivingPlay_isRejectedKeepsState`() {
        val state = machine.initial(4_000L)
        val result = machine.reduce(state, PlaybackResumeEvent.Play)
        assertEquals(state, result.next)
        assertTrue(result.action is ResumeAction.Rejected)
    }

    @Test
    fun `bufferingCycle_entersAndExits`() {
        val state = playing(position = 9_000L, saved = 9_000L, lastSavedAt = 1_000L)
        val buffering = machine.reduce(state, PlaybackResumeEvent.StartBuffering).next
        assertTrue(buffering is PlaybackResumeState.Buffering)
        val backToPlaying = machine.reduce(buffering, PlaybackResumeEvent.EndBuffering).next
        assertEquals(state, backToPlaying)
    }

    @Test
    fun `pauseSavesPositionExplicitly`() {
        val state = playing(position = 7_000L, saved = 6_000L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.Pause(atTimeMs = 3_000L))
        val paused = result.next as PlaybackResumeState.Paused
        assertEquals(7_000L, paused.positionMs)
        assertEquals(7_000L, paused.savedPositionMs)
        assertEquals(ResumeAction.SavePosition(7_000L), result.action)
    }

    @Test
    fun `failedThenRetry_resumesFromSavedPosition`() {
        val failed = PlaybackResumeState.Failed(
            reason = PlaybackErrorReason.DecodeFailure("corrupt"),
            positionMs = 9_000L,
            savedPositionMs = 9_000L,
            lastSavedAtMs = 1_000L,
            durationMs = 60_000L,
        )
        val result = machine.reduce(failed, PlaybackResumeEvent.Retry)
        assertEquals(PlaybackResumeState.Ready(9_000L, 60_000L), result.next)
    }

    @Test
    fun `completedMidEpisode_markedResumable`() {
        val state = playing(position = 10_000L, saved = 10_000L, lastSavedAt = 1_000L)
        val result = machine.reduce(state, PlaybackResumeEvent.Complete)
        val completed = result.next as PlaybackResumeState.Completed
        assertTrue(completed.resumable)
        assertEquals(10_000L, completed.endPositionMs)
    }

    @Test
    fun `completedNearTail_markedNotResumable`() {
        val state = playing(position = 59_000L, saved = 59_000L, lastSavedAt = 1_000L)
        val result = machine.reduce(state, PlaybackResumeEvent.Complete)
        val completed = result.next as PlaybackResumeState.Completed
        assertFalse(completed.resumable)
    }

    @Test
    fun `completedWithUnknownDuration_notResumable`() {
        val state = playing(position = 10_000L, saved = 10_000L, lastSavedAt = 1_000L, duration = null)
        val result = machine.reduce(state, PlaybackResumeEvent.Complete)
        val completed = result.next as PlaybackResumeState.Completed
        assertFalse(completed.resumable)
        assertEquals(null, completed.durationMs)
    }

    @Test
    fun `failureReasonIsRetainedOnState`() {
        val state = playing(position = 3_000L, saved = 3_000L, lastSavedAt = 500L)
        val reason = PlaybackErrorReason.SourceUnavailable("empty body")
        val result = machine.reduce(state, PlaybackResumeEvent.Fail(reason))
        val failed = result.next as PlaybackResumeState.Failed
        assertEquals(reason, failed.reason)
    }

    @Test
    fun `bufferingTickUpdatesPositionWithoutSaving`() {
        val buffering = PlaybackResumeState.Buffering(4_000L, 4_000L, 1_000L, 60_000L)
        val result = machine.reduce(buffering, PlaybackResumeEvent.PositionTick(8_000L, atTimeMs = 2_000L))
        val next = result.next as PlaybackResumeState.Buffering
        assertEquals(8_000L, next.positionMs)
        assertEquals(4_000L, next.savedPositionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `retryFromFailedWithUnknownDuration_staysDeferred`() {
        val failed = PlaybackResumeState.Failed(
            reason = PlaybackErrorReason.NetworkFailure("reset"),
            positionMs = 6_000L,
            savedPositionMs = 6_000L,
            lastSavedAtMs = 800L,
            durationMs = null,
        )
        val result = machine.reduce(failed, PlaybackResumeEvent.Retry)
        assertEquals(PlaybackResumeState.Ready(6_000L, null), result.next)
    }
}
