package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 倍速档状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：初始原速、升一档、连续升到顶且不再上溢、降一档、连续降到底且不再下溢、直接设合法档、
 * 设非表内正值拒绝、设零 / 负拒绝、记忆恢复命中、记忆非表内回落 1.0 标回落、记忆 null 回落、
 * 记忆负数回落、幂等、升后降回原档、下界 0.5、上界 3.0、档表顺序稳定、拒绝态保留前档、
 * 事件归并分发、来源携带、既有 2.5 不在新档表。断言全部针对真实裁决结果。
 */
class PlaybackSpeedLadderTest {

    private val ladder = PlaybackSpeedLadder

    /** 取状态内当前档位；无档位（拒绝态无前档）返回 null。 */
    private fun tierOf(state: PlaybackSpeedState): PlaybackSpeedTier? = when (state) {
        is PlaybackSpeedState.Set -> state.tier
        is PlaybackSpeedState.AtTop -> state.current
        is PlaybackSpeedState.AtBottom -> state.current
        is PlaybackSpeedState.Restored -> state.tier
        is PlaybackSpeedState.Rejected -> state.previous
    }

    private fun ratioOf(state: PlaybackSpeedState): Float =
        tierOf(state)?.ratio ?: Float.NaN

    @Test
    fun `initial_isNormalOneSpeed`() {
        val state = ladder.initial()
        assertTrue(state is PlaybackSpeedState.Set)
        assertEquals(1.0f, ratioOf(state), 0f)
    }

    @Test
    fun `stepUp_fromNormal_movesTo1_25`() {
        val state = ladder.stepUp(ladder.initial())
        assertEquals(1.25f, ratioOf(state), 0f)
        assertTrue(state is PlaybackSpeedState.Set)
    }

    @Test
    fun `stepUp_repeatedly_reachesTopAt3_0_andStays`() {
        var state: PlaybackSpeedState = ladder.initial()
        repeat(PlaybackSpeedTier.ordered.size) {
            state = ladder.stepUp(state)
        }
        val top = state as PlaybackSpeedState.AtTop
        assertEquals(3.0f, top.current.ratio, 0f)
        assertEquals(PlaybackSpeedPolicy.UPPER_BOUND, top.upperBound)
        // 到顶后再升一次，仍为到顶态，不上溢出档表。
        val again = ladder.stepUp(state)
        assertTrue(again is PlaybackSpeedState.AtTop)
        assertEquals(3.0f, ratioOf(again), 0f)
    }

    @Test
    fun `stepDown_fromNormal_movesTo0_75`() {
        val state = ladder.stepDown(ladder.initial())
        assertEquals(0.75f, ratioOf(state), 0f)
        assertTrue(state is PlaybackSpeedState.Set)
    }

    @Test
    fun `stepDown_repeatedly_reachesBottomAt0_5_andStays`() {
        var state: PlaybackSpeedState = ladder.initial()
        repeat(PlaybackSpeedTier.ordered.size) {
            state = ladder.stepDown(state)
        }
        val bottom = state as PlaybackSpeedState.AtBottom
        assertEquals(0.5f, bottom.current.ratio, 0f)
        assertEquals(PlaybackSpeedPolicy.LOWER_BOUND, bottom.lowerBound)
        // 到底后再降一次，仍为到底态，不下溢出档表。
        val again = ladder.stepDown(state)
        assertTrue(again is PlaybackSpeedState.AtBottom)
        assertEquals(0.5f, ratioOf(again), 0f)
    }

    @Test
    fun `setRatio_validTier_setsThatTier`() {
        val state = ladder.setRatio(ladder.initial(), 1.5f)
        assertTrue(state is PlaybackSpeedState.Set)
        assertEquals(1.5f, ratioOf(state), 0f)
    }

    @Test
    fun `setRatio_nonTablePositive_rejected`() {
        val state = ladder.setRatio(ladder.initial(), 1.1f)
        val rejected = state as PlaybackSpeedState.Rejected
        assertTrue(rejected.reason is SpeedRejectReason.NotInTable)
        assertEquals(1.1f, (rejected.reason as SpeedRejectReason.NotInTable).requested, 0f)
        // 拒绝前档位保留为初始 1.0。
        assertEquals(1.0f, ratioOf(state), 0f)
    }

    @Test
    fun `setRatio_negative_rejected`() {
        val state = ladder.setRatio(ladder.initial(), -0.5f)
        val rejected = state as PlaybackSpeedState.Rejected
        assertTrue(rejected.reason is SpeedRejectReason.NonPositive)
        assertEquals(-0.5f, (rejected.reason as SpeedRejectReason.NonPositive).requested, 0f)
    }

    @Test
    fun `setRatio_zero_rejected`() {
        val state = ladder.setRatio(ladder.initial(), 0f)
        assertTrue(state is PlaybackSpeedState.Rejected)
        assertTrue((state as PlaybackSpeedState.Rejected).reason is SpeedRejectReason.NonPositive)
    }

    @Test
    fun `restoreMemory_hitTier_restoresThatTierWithoutFallback`() {
        val state = ladder.restoreMemory(1.75f, RestoreSource.PersistedPreference)
        val restored = state as PlaybackSpeedState.Restored
        assertEquals(1.75f, restored.tier.ratio, 0f)
        assertFalse(restored.fellBack)
        assertEquals(RestoreSource.PersistedPreference, restored.source)
    }

    @Test
    fun `restoreMemory_nonTable_fallsBackToOneMarked`() {
        val state = ladder.restoreMemory(1.1f, RestoreSource.SessionMemory)
        val restored = state as PlaybackSpeedState.Restored
        assertEquals(1.0f, restored.tier.ratio, 0f)
        assertTrue(restored.fellBack)
        assertEquals(RestoreSource.SessionMemory, restored.source)
    }

    @Test
    fun `restoreMemory_null_fallsBackToOneMarked`() {
        val state = ladder.restoreMemory(null, RestoreSource.BuiltinDefault)
        val restored = state as PlaybackSpeedState.Restored
        assertEquals(1.0f, restored.tier.ratio, 0f)
        assertTrue(restored.fellBack)
    }

    @Test
    fun `restoreMemory_negative_fallsBackToOneMarked`() {
        val state = ladder.restoreMemory(-2f, RestoreSource.PersistedPreference)
        val restored = state as PlaybackSpeedState.Restored
        assertEquals(1.0f, restored.tier.ratio, 0f)
        assertTrue(restored.fellBack)
    }

    @Test
    fun `setSameTierTwice_idempotent`() {
        val first = ladder.setRatio(ladder.initial(), 2.0f)
        val second = ladder.setRatio(first, 2.0f)
        assertEquals(tierOf(first), tierOf(second))
        assertTrue(second is PlaybackSpeedState.Set)
    }

    @Test
    fun `stepUpThenStepDown_returnsOriginalTier`() {
        val start = ladder.initial()
        val raised = ladder.stepUp(start)
        val lowered = ladder.stepDown(raised)
        assertEquals(ratioOf(start), ratioOf(lowered), 0f)
        assertEquals(tierOf(start), tierOf(lowered))
    }

    @Test
    fun `bottomBound_stepDownAgain_staysAtBottom`() {
        var state: PlaybackSpeedState = ladder.initial()
        repeat(3) { state = ladder.stepDown(state) }
        assertEquals(0.5f, ratioOf(state), 0f)
        val again = ladder.stepDown(state)
        assertTrue(again is PlaybackSpeedState.AtBottom)
        assertEquals(0.5f, ratioOf(again), 0f)
    }

    @Test
    fun `topBound_stepUpAgain_staysAtTop`() {
        var state: PlaybackSpeedState = ladder.initial()
        repeat(5) { state = ladder.stepUp(state) }
        assertEquals(3.0f, ratioOf(state), 0f)
        val again = ladder.stepUp(state)
        assertTrue(again is PlaybackSpeedState.AtTop)
        assertEquals(3.0f, ratioOf(again), 0f)
    }

    @Test
    fun `tierTable_orderIsAscending`() {
        val ratios = PlaybackSpeedTier.ordered.map { it.ratio }
        assertEquals(listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 3.0f), ratios)
        assertTrue(ratios == ratios.sorted())
    }

    @Test
    fun `rejectedState_keepsPreviousTier`() {
        val prior = ladder.setRatio(ladder.initial(), 1.75f)
        val rejected = ladder.setRatio(prior, 9.9f)
        assertTrue(rejected is PlaybackSpeedState.Rejected)
        assertEquals(1.75f, ratioOf(rejected), 0f)
    }

    @Test
    fun `reduce_dispatchSpeedUp_matchesDirectStepUp`() {
        val state = ladder.initial()
        val viaEvent = ladder.reduce(state, PlaybackSpeedEvent.SpeedUp)
        val direct = ladder.stepUp(state)
        assertEquals(tierOf(direct), tierOf(viaEvent))
    }

    @Test
    fun `reduce_dispatchRestoreMemory_carriesSource`() {
        val state = ladder.reduce(
            ladder.initial(),
            PlaybackSpeedEvent.RestoreMemory(0.75f, RestoreSource.SessionMemory),
        )
        val restored = state as PlaybackSpeedState.Restored
        assertEquals(0.75f, restored.tier.ratio, 0f)
        assertEquals(RestoreSource.SessionMemory, restored.source)
        assertFalse(restored.fellBack)
    }

    @Test
    fun `legacy2_5_isNotInCurrentTable`() {
        // 既有 gsy 档位表含 2.5（VideoPlayer.kt:403），本件档表不含 2.5，应拒绝。
        assertNull(PlaybackSpeedTier.byRatio(2.5f))
        val state = ladder.setRatio(ladder.initial(), 2.5f)
        assertTrue(state is PlaybackSpeedState.Rejected)
    }

    @Test
    fun `bounds_matchPolicyLowerUpper`() {
        assertEquals(0.5f, PlaybackSpeedPolicy.LOWER_BOUND.ratio, 0f)
        assertEquals(3.0f, PlaybackSpeedPolicy.UPPER_BOUND.ratio, 0f)
        assertEquals(1.0f, PlaybackSpeedPolicy.DEFAULT_TIER.ratio, 0f)
    }
}
