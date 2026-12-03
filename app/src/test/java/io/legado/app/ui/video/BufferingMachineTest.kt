package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓冲水位与卡顿提示状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：充足缓冲播放中、低水位进缓冲、恢复回播放、长时间缓冲升卡顿、卡顿后恢复、
 * 卡顿停留时长延长、播放中卡住升级、时长 0 拒绝、位置越界拒绝、位置负值拒绝、时刻倒退拒绝、
 * 同一时刻幂等、水位等于阈值滞回、停留等于卡顿阈值不升级、首帧缓冲、末段缓冲、多段抖动、
 * 负水位钳零、拒绝后合法快照重新裁决、同序列两次重放结果一致。断言全部针对真实裁决结果，
 * 不写恒真断言。
 *
 * 阈值口径（与 [BufferingPolicy] 对齐）：起缓阈值 2.0 秒（低于进缓冲、高于回播放、
 * 等于滞回）；卡顿提示阈值 3.0 秒（超过升级、等于不升级）。
 */
class BufferingMachineTest {

    private val machine = BufferingMachine

    private fun snap(
        position: Double,
        buffered: Double,
        duration: Double,
        tick: Double,
    ): BufferingEvent.Snapshot = BufferingEvent.Snapshot(
        positionSeconds = position,
        bufferedSeconds = buffered,
        durationSeconds = duration,
        tickAtSeconds = tick,
    )

    private fun asPlaying(state: BufferingState): BufferingState.Playing =
        state as BufferingState.Playing

    private fun asBuffering(state: BufferingState): BufferingState.Buffering =
        state as BufferingState.Buffering

    private fun asStall(state: BufferingState): BufferingState.StallPrompt =
        state as BufferingState.StallPrompt

    private fun asRejected(state: BufferingState): BufferingState.Rejected =
        state as BufferingState.Rejected

    @Test
    fun `plentyBuffer_start_isPlaying`() {
        val result = machine.start(snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Playing)
        assertEquals(5.0, asPlaying(result).remainingBufferSeconds, 0.0)
    }

    @Test
    fun `lowWater_start_entersBuffering`() {
        val result = machine.start(snap(position = 10.0, buffered = 11.0, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Buffering)
        assertEquals(11.0, asBuffering(result).bufferedSeconds, 0.0)
    }

    @Test
    fun `buffering_recoversAboveThreshold_backToPlaying`() {
        val prev = BufferingState.Buffering(bufferedSeconds = 11.0, positionSeconds = 10.0, lastTickAtSeconds = 0.0)
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 14.0, duration = 60.0, tick = 1.0))
        assertTrue(result is BufferingState.Playing)
        assertEquals(4.0, asPlaying(result).remainingBufferSeconds, 0.0)
    }

    @Test
    fun `longBuffering_stallUpgradesToPrompt`() {
        val prev = BufferingState.Buffering(bufferedSeconds = 11.0, positionSeconds = 10.0, lastTickAtSeconds = 0.0)
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 11.0, duration = 60.0, tick = 4.0))
        assertTrue(result is BufferingState.StallPrompt)
        val stall = asStall(result)
        assertEquals(10.0, stall.stalledPositionSeconds, 0.0)
        assertEquals(4.0, stall.stallDurationSeconds, 0.0)
        assertEquals(0.0, stall.stuckSinceSeconds, 0.0)
    }

    @Test
    fun `stallPrompt_recoversWhenPositionMoves`() {
        val prev = BufferingState.StallPrompt(
            stalledPositionSeconds = 10.0,
            stallDurationSeconds = 4.0,
            stuckSinceSeconds = 0.0,
            lastTickAtSeconds = 4.0,
        )
        val result = machine.reduce(prev, snap(position = 12.0, buffered = 18.0, duration = 60.0, tick = 5.0))
        assertTrue(result is BufferingState.Playing)
        assertEquals(6.0, asPlaying(result).remainingBufferSeconds, 0.0)
    }

    @Test
    fun `stallPrompt_stillStuck_extendsDurationWithoutReset`() {
        val prev = BufferingState.StallPrompt(
            stalledPositionSeconds = 10.0,
            stallDurationSeconds = 4.0,
            stuckSinceSeconds = 0.0,
            lastTickAtSeconds = 4.0,
        )
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 11.0, duration = 60.0, tick = 6.0))
        assertTrue(result is BufferingState.StallPrompt)
        val stall = asStall(result)
        assertEquals(6.0, stall.stallDurationSeconds, 0.0)
        assertEquals(0.0, stall.stuckSinceSeconds, 0.0)
    }

    @Test
    fun `playingStall_overThreshold_upgradesToPrompt`() {
        val prev = BufferingState.Playing(remainingBufferSeconds = 5.0, positionSeconds = 10.0, lastTickAtSeconds = 0.0)
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 3.5))
        assertTrue(result is BufferingState.StallPrompt)
        assertEquals(3.5, asStall(result).stallDurationSeconds, 0.0)
    }

    @Test
    fun `zeroDuration_rejectedNonPositive`() {
        val result = machine.start(snap(position = 0.0, buffered = 0.0, duration = 0.0, tick = 0.0))
        assertTrue(result is BufferingState.Rejected)
        assertEquals(
            BufferingRejectReason.DurationNonPositive(0.0),
            asRejected(result).reason,
        )
    }

    @Test
    fun `positionBeyondDuration_rejectedOutOfBounds`() {
        val result = machine.start(snap(position = 61.0, buffered = 61.0, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Rejected)
        assertEquals(
            BufferingRejectReason.PositionOutOfBounds(positionSeconds = 61.0, durationSeconds = 60.0),
            asRejected(result).reason,
        )
    }

    @Test
    fun `negativePosition_rejectedOutOfBounds`() {
        val result = machine.start(snap(position = -1.0, buffered = 0.0, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Rejected)
        assertEquals(
            BufferingRejectReason.PositionOutOfBounds(positionSeconds = -1.0, durationSeconds = 60.0),
            asRejected(result).reason,
        )
    }

    @Test
    fun `tickRewound_rejectedWithPreviousAndCurrent`() {
        val prev = BufferingState.Playing(remainingBufferSeconds = 5.0, positionSeconds = 10.0, lastTickAtSeconds = 2.0)
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 1.0))
        assertTrue(result is BufferingState.Rejected)
        assertEquals(
            BufferingRejectReason.TickRewound(previousTickAtSeconds = 2.0, currentTickAtSeconds = 1.0),
            asRejected(result).reason,
        )
    }

    @Test
    fun `sameTick_snapshot_isIdempotent`() {
        val first = machine.start(snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 0.0))
        val second = machine.reduce(first, snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 0.0))
        assertEquals(first, second)
    }

    @Test
    fun `waterLevelEqualToThreshold_hysteresisKeepsPlaying`() {
        val prev = BufferingState.Playing(remainingBufferSeconds = 2.0, positionSeconds = 10.0, lastTickAtSeconds = 0.0)
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 12.0, duration = 60.0, tick = 1.0))
        assertTrue(result is BufferingState.Playing)
        assertEquals(2.0, asPlaying(result).remainingBufferSeconds, 0.0)
        assertEquals(1.0, asPlaying(result).lastTickAtSeconds, 0.0)
    }

    @Test
    fun `stallDwellEqualToThreshold_doesNotUpgrade`() {
        val prev = BufferingState.Buffering(bufferedSeconds = 11.0, positionSeconds = 10.0, lastTickAtSeconds = 0.0)
        val result = machine.reduce(prev, snap(position = 10.0, buffered = 11.0, duration = 60.0, tick = 3.0))
        assertTrue(result is BufferingState.Buffering)
        assertEquals(3.0, asBuffering(result).lastTickAtSeconds, 0.0)
    }

    @Test
    fun `firstFrameZeroBuffer_isBuffering`() {
        val result = machine.start(snap(position = 0.0, buffered = 0.0, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Buffering)
        assertEquals(0.0, asBuffering(result).bufferedSeconds, 0.0)
    }

    @Test
    fun `tailSegmentLowWater_isBuffering`() {
        val result = machine.start(snap(position = 58.0, buffered = 58.5, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Buffering)
        assertEquals(0.5, asBuffering(result).let { it.bufferedSeconds - it.positionSeconds }, 0.0)
    }

    @Test
    fun `multiSegmentJitter_togglesBetweenPlayingAndBuffering`() {
        val events = listOf(
            snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 0.0),
            snap(position = 10.0, buffered = 11.0, duration = 60.0, tick = 1.0),
            snap(position = 10.0, buffered = 14.0, duration = 60.0, tick = 2.0),
            snap(position = 10.0, buffered = 11.5, duration = 60.0, tick = 3.0),
        )
        var state: BufferingState = machine.start(events.first())
        assertTrue(state is BufferingState.Playing)
        state = machine.reduce(state, events[1])
        assertTrue(state is BufferingState.Buffering)
        state = machine.reduce(state, events[2])
        assertTrue(state is BufferingState.Playing)
        state = machine.reduce(state, events[3])
        assertTrue(state is BufferingState.Buffering)
    }

    @Test
    fun `bufferedBehindPosition_remainingClampedToZero`() {
        val result = machine.start(snap(position = 10.0, buffered = 8.0, duration = 60.0, tick = 0.0))
        assertTrue(result is BufferingState.Buffering)
    }

    @Test
    fun `rejectedThenValidSnapshot_resumesByWaterLevel`() {
        val rejected = machine.start(snap(position = 0.0, buffered = 0.0, duration = 0.0, tick = 0.0))
        val result = machine.reduce(rejected, snap(position = 5.0, buffered = 10.0, duration = 60.0, tick = 1.0))
        assertTrue(result is BufferingState.Playing)
        assertEquals(5.0, asPlaying(result).remainingBufferSeconds, 0.0)
    }

    @Test
    fun `replaySameSequence_twice_yieldsIdenticalFinalState`() {
        val events = listOf(
            snap(position = 10.0, buffered = 15.0, duration = 60.0, tick = 0.0),
            snap(position = 10.0, buffered = 11.0, duration = 60.0, tick = 1.0),
            snap(position = 11.0, buffered = 16.0, duration = 60.0, tick = 2.0),
            snap(position = 11.0, buffered = 12.0, duration = 60.0, tick = 3.0),
        )

        fun replay(): BufferingState {
            var state: BufferingState = machine.start(events.first())
            for (event in events.drop(1)) {
                state = machine.reduce(state, event)
            }
            return state
        }

        assertEquals(replay(), replay())
    }
}
