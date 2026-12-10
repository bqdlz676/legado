package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB222 · 播放进度与续播恢复（PlaybackResumeState / PlaybackResumeMachine）决策表回归 pin 测试。
 *
 * 本件只钉既有行为，不引入新语义：每条断言注释标注被 pin 的源码文件与行号；只用公开签名
 * （[PlaybackResumeMachine.initial] / [PlaybackResumeMachine.reduce] 与公开状态、事件、
 * 原因码、落盘动作、策略常量），不反射私有成员、不新增 API。纯 JVM，不引平台 / androidx /
 * 阅读页包类型。节流间隔 / 位移 / 片尾余量沿用既有实现，不新增口径。
 *
 * 覆盖口径：策略常量现值、就绪主路径恢复位置、负值 / 超时长钳制边界、零时长钳零、
 * 未开始态收 Play 拒绝且状态原样、节流位移闸 / 间隔闸 / 双闸通过、出错保留进度、
 * 重复就绪幂等、可续播两档（中段可续 / 片尾余量内不可续）、已结束重播归零、出错重试回落盘位、
 * 缓冲期进度更新不落盘。
 */
class VideoPin2PlaybackResumeContractTest {

    private val machine = PlaybackResumeMachine

    private fun playing(
        position: Long,
        saved: Long,
        lastSavedAt: Long,
        duration: Long? = 60_000L,
    ) = PlaybackResumeState.Playing(position, saved, lastSavedAt, duration)

    @Test
    fun `policyConstants_pinnedToExistingSourceValues`() {
        // pin: PlaybackResumeState.kt:20 两次落盘最小间隔 = 1000ms；沿用既有实现，不新增口径。
        assertEquals(1_000L, PlaybackResumePolicy.MIN_SAVE_INTERVAL_MS)
        // pin: PlaybackResumeState.kt:23 最小落盘位移 = 5000ms；沿用既有实现，不新增口径。
        assertEquals(5_000L, PlaybackResumePolicy.MIN_SAVE_DISPLACEMENT_MS)
        // pin: PlaybackResumeState.kt:26 片尾不可续余量 = 5000ms；沿用既有实现，不新增口径。
        assertEquals(5_000L, PlaybackResumePolicy.ENDING_MARGIN_MS)
    }

    @Test
    fun `mainPath_sourceReady_restoresStoredPosition`() {
        // pin: PlaybackResumeMachine.kt:45 续播位置先钳制；:53-61 落 Ready，动作 Keep。
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = 12_000L),
        )

        assertEquals(PlaybackResumeState.Ready(12_000L, 60_000L), result.next)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `boundary_clampNegativeToZeroAndOverDurationToTail`() {
        // pin: PlaybackResumeMachine.kt:318 负值归 0；:321 已知时长钳到 [0, duration-1] 闭尾。
        val negative = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = -500L),
        )
        assertEquals(PlaybackResumeState.Ready(0L, 60_000L), negative.next)

        val overBound = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = 999_999L),
        )
        assertEquals(PlaybackResumeState.Ready(59_999L, 60_000L), overBound.next)
    }

    @Test
    fun `boundary_zeroDuration_resumeClampedToZero`() {
        // pin: PlaybackResumeMachine.kt:320 零 / 负时长归 0。
        val result = machine.reduce(
            machine.initial(),
            PlaybackResumeEvent.SourceReady(durationMs = 0L, storedResumeMs = 12_345L),
        )
        assertEquals(PlaybackResumeState.Ready(0L, 0L), result.next)
    }

    @Test
    fun `reject_notStartedPlay_stateKeptAndActionRejected`() {
        // pin: PlaybackResumeMachine.kt:145 其余态拒 Play；:363-364 拒绝态原样保留，动作 Rejected。
        val state = machine.initial(4_000L)
        val result = machine.reduce(state, PlaybackResumeEvent.Play)

        assertEquals(state, result.next)
        assertTrue(result.action is ResumeAction.Rejected)
    }

    @Test
    fun `throttle_belowMinimumDisplacement_doesNotSave`() {
        // pin: PlaybackResumeMachine.kt:331 位移不足最小位移 → 不落盘。
        val state = playing(position = 0L, saved = 0L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.PositionTick(2_000L, atTimeMs = 5_000L))

        val next = result.next as PlaybackResumeState.Playing
        assertEquals(0L, next.savedPositionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `throttle_withinMinimumInterval_doesNotSave`() {
        // pin: PlaybackResumeMachine.kt:332 距上次落盘未达最小间隔 → 不落盘。
        val state = playing(position = 10_000L, saved = 0L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.PositionTick(10_000L, atTimeMs = 500L))

        val next = result.next as PlaybackResumeState.Playing
        assertEquals(0L, next.savedPositionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `throttle_passesBothGates_savesPosition`() {
        // pin: PlaybackResumeMachine.kt:333 位移与间隔双闸通过；:185-189 落 SavePosition。
        val state = playing(position = 0L, saved = 0L, lastSavedAt = 0L)
        val result = machine.reduce(state, PlaybackResumeEvent.PositionTick(10_000L, atTimeMs = 2_000L))

        val next = result.next as PlaybackResumeState.Playing
        assertEquals(10_000L, next.savedPositionMs)
        // lastSavedAtMs 记本次落盘时刻 event.atTimeMs=2000，非落盘位置；
        // 依据同仓订正提交 993294edb（落盘时刻断言订正为 tick atTimeMs）。
        assertEquals(2_000L, next.lastSavedAtMs)
        assertEquals(ResumeAction.SavePosition(10_000L), result.action)
    }

    @Test
    fun `failEvent_preservesPositionAndSaved`() {
        // pin: PlaybackResumeMachine.kt:245-249 播放中出错保留出错前位置与落盘位置；动作 Keep 不落盘。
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
    fun `idempotent_repeatedReadySamePositionUnchanged`() {
        // pin: PlaybackResumeMachine.kt:47-52 就绪态收到同位置同时长就绪事件，状态与动作均不变。
        val ready = PlaybackResumeState.Ready(12_000L, 60_000L)
        val result = machine.reduce(
            ready,
            PlaybackResumeEvent.SourceReady(durationMs = 60_000L, storedResumeMs = 12_000L),
        )

        assertEquals(ready, result.next)
        assertEquals(ResumeAction.Keep, result.action)
    }

    @Test
    fun `complete_midEpisodeResumable_nearTailNotResumable`() {
        // pin: PlaybackResumeMachine.kt:337-341 距片尾余量之外才可续；:340 position < duration - margin。
        val mid = machine.reduce(
            playing(position = 10_000L, saved = 10_000L, lastSavedAt = 1_000L),
            PlaybackResumeEvent.Complete,
        )
        assertTrue((mid.next as PlaybackResumeState.Completed).resumable)

        val tail = machine.reduce(
            playing(position = 59_000L, saved = 59_000L, lastSavedAt = 1_000L),
            PlaybackResumeEvent.Complete,
        )
        assertFalse((tail.next as PlaybackResumeState.Completed).resumable)
    }

    @Test
    fun `completedReplay_restartsFromZero`() {
        // pin: PlaybackResumeMachine.kt:295-300 已结束态重播回到 Ready，起播位置归零。
        val completed = PlaybackResumeState.Completed(
            resumable = false, endPositionMs = 59_999L, durationMs = 60_000L,
        )
        val result = machine.reduce(completed, PlaybackResumeEvent.Replay)

        assertEquals(PlaybackResumeState.Ready(0L, 60_000L), result.next)
    }

    @Test
    fun `failedRetry_resumesFromSavedPosition`() {
        // pin: PlaybackResumeMachine.kt:303-314 出错后重试：以最近落盘位置钳制后回到 Ready。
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
    fun `bufferingTick_updatesPositionKeepsSaved`() {
        // pin: PlaybackResumeMachine.kt:198-202 缓冲期只更新实时位置，落盘位置与动作保持。
        val buffering = PlaybackResumeState.Buffering(4_000L, 4_000L, 1_000L, 60_000L)
        val result = machine.reduce(
            buffering,
            PlaybackResumeEvent.PositionTick(8_000L, atTimeMs = 2_000L),
        )

        val next = result.next as PlaybackResumeState.Buffering
        assertEquals(8_000L, next.positionMs)
        assertEquals(4_000L, next.savedPositionMs)
        assertEquals(ResumeAction.Keep, result.action)
    }
}
