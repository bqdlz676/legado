package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 控件自动隐藏计时状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：播放中倒计时归零隐藏（阈值内 / 恰好阈值 / 超阈值）、暂停不隐藏、拖拽挂起、
 * 隐藏态心跳不回显、唤出重置（隐藏唤出 / 播放中重置 / 拖拽并发不重置 / 连续唤出幂等）、
 * 起拖冻结（播放中 / 暂停 / 隐藏拒绝 / 结束态拒绝）、结束拖拽恢复基线、暂停 / 恢复 / 结束
 * 迁移、结束态冻结、六类边界拒绝（时长非正零与负、耗时超两倍窗口、恰好两倍放行、倒退、
 * 负值）、无在拖结束拖拽无操作、事件序列、缺省常量为正。断言全部针对真实裁决结果，不断言恒真。
 */
class PlayerAutoHideJudgerTest {

    private companion object {
        const val HIDE: Long = 3_000L
        const val STALE_BOUND: Long = 6_000L
    }

    private fun reduce(
        state: PlayerAutoHideState,
        event: PlayerAutoHideEvent,
        elapsedMs: Long = 0L,
        hideDurationMs: Long = HIDE,
    ) = PlayerAutoHideJudger.reduce(state, event, elapsedMs, hideDurationMs)

    private fun rejectedReason(state: PlayerAutoHideState): PlayerAutoHideRejectReason {
        assertTrue("应落拒绝态，实际 $state", state is PlayerAutoHideState.Rejected)
        return (state as PlayerAutoHideState.Rejected).reason
    }

    // —— 播放中倒计时 ——

    @Test
    fun `playing tick below duration stays visible playing`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(1_000L), PlayerAutoHideEvent.Tick, 1_000L)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(1_000L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `playing tick at threshold hides`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, HIDE)
        assertTrue(state is PlayerAutoHideState.Hidden)
    }

    @Test
    fun `playing tick beyond threshold hides`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, 3_500L)
        assertTrue(state is PlayerAutoHideState.Hidden)
    }

    // —— 暂停 / 拖拽 / 隐藏 / 结束态不隐藏 ——

    @Test
    fun `paused tick does not hide and keeps frozen baseline`() {
        val state = reduce(PlayerAutoHideState.VisiblePaused(2_000L), PlayerAutoHideEvent.Tick, 4_000L)
        assertTrue(state is PlayerAutoHideState.VisiblePaused)
        assertEquals(2_000L, (state as PlayerAutoHideState.VisiblePaused).elapsedMs)
    }

    @Test
    fun `dragging tick suspends timer and keeps frozen baseline`() {
        val dragging = PlayerAutoHideState.VisibleDragging(
            PlayerAutoHideDragOrigin.PLAYING,
            1_500L,
        )
        val state = reduce(dragging, PlayerAutoHideEvent.Tick, 5_000L)
        assertTrue(state is PlayerAutoHideState.VisibleDragging)
        val after = state as PlayerAutoHideState.VisibleDragging
        assertEquals(PlayerAutoHideDragOrigin.PLAYING, after.origin)
        assertEquals(1_500L, after.frozenElapsedMs)
    }

    @Test
    fun `hidden tick stays hidden`() {
        val state = reduce(PlayerAutoHideState.Hidden, PlayerAutoHideEvent.Tick, 100L)
        assertTrue(state is PlayerAutoHideState.Hidden)
    }

    @Test
    fun `ended tick stays ended and frozen`() {
        val state = reduce(PlayerAutoHideState.Ended(0L), PlayerAutoHideEvent.Tick, 5_000L)
        assertTrue(state is PlayerAutoHideState.Ended)
        assertEquals(0L, (state as PlayerAutoHideState.Ended).elapsedMs)
    }

    // —— 唤出重置 ——

    @Test
    fun `summon from hidden reshows playing with zero baseline`() {
        val state = reduce(PlayerAutoHideState.Hidden, PlayerAutoHideEvent.Summon)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(0L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `summon in playing resets elapsed to zero`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(2_000L), PlayerAutoHideEvent.Summon)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(0L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `summon during drag does not reset frozen baseline`() {
        val dragging = PlayerAutoHideState.VisibleDragging(
            PlayerAutoHideDragOrigin.PLAYING,
            1_500L,
        )
        val state = reduce(dragging, PlayerAutoHideEvent.Summon)
        assertTrue(state is PlayerAutoHideState.VisibleDragging)
        assertEquals(1_500L, (state as PlayerAutoHideState.VisibleDragging).frozenElapsedMs)
    }

    @Test
    fun `consecutive summon idempotent reset to zero`() {
        var state: PlayerAutoHideState = PlayerAutoHideState.VisiblePlaying(500L)
        state = reduce(state, PlayerAutoHideEvent.Summon)
        state = reduce(state, PlayerAutoHideEvent.Summon)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(0L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `summon in ended does not restart countdown`() {
        val state = reduce(PlayerAutoHideState.Ended(0L), PlayerAutoHideEvent.Summon)
        assertTrue(state is PlayerAutoHideState.Ended)
    }

    // —— 拖拽挂起与恢复 ——

    @Test
    fun `drag start freezes playing baseline`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(1_200L), PlayerAutoHideEvent.DragStart)
        assertTrue(state is PlayerAutoHideState.VisibleDragging)
        val dragging = state as PlayerAutoHideState.VisibleDragging
        assertEquals(PlayerAutoHideDragOrigin.PLAYING, dragging.origin)
        assertEquals(1_200L, dragging.frozenElapsedMs)
    }

    @Test
    fun `drag start from paused freezes paused baseline`() {
        val state = reduce(PlayerAutoHideState.VisiblePaused(800L), PlayerAutoHideEvent.DragStart)
        assertTrue(state is PlayerAutoHideState.VisibleDragging)
        val dragging = state as PlayerAutoHideState.VisibleDragging
        assertEquals(PlayerAutoHideDragOrigin.PAUSED, dragging.origin)
        assertEquals(800L, dragging.frozenElapsedMs)
    }

    @Test
    fun `drag start while hidden rejected`() {
        val reason = rejectedReason(reduce(PlayerAutoHideState.Hidden, PlayerAutoHideEvent.DragStart))
        assertTrue(reason is PlayerAutoHideRejectReason.DragWhileHidden)
    }

    @Test
    fun `drag start from ended rejected`() {
        val reason = rejectedReason(
            reduce(PlayerAutoHideState.Ended(1_000L), PlayerAutoHideEvent.DragStart),
        )
        assertTrue(reason is PlayerAutoHideRejectReason.DragFromEnded)
    }

    @Test
    fun `drag end resumes playing from frozen baseline`() {
        val dragging = PlayerAutoHideState.VisibleDragging(
            PlayerAutoHideDragOrigin.PLAYING,
            1_500L,
        )
        val state = reduce(dragging, PlayerAutoHideEvent.DragEnd)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(1_500L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `drag end resumes paused from frozen baseline`() {
        val dragging = PlayerAutoHideState.VisibleDragging(
            PlayerAutoHideDragOrigin.PAUSED,
            900L,
        )
        val state = reduce(dragging, PlayerAutoHideEvent.DragEnd)
        assertTrue(state is PlayerAutoHideState.VisiblePaused)
        assertEquals(900L, (state as PlayerAutoHideState.VisiblePaused).elapsedMs)
    }

    @Test
    fun `drag end without active drag is no-op`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(500L), PlayerAutoHideEvent.DragEnd)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(500L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    // —— 暂停 / 恢复 / 结束迁移 ——

    @Test
    fun `pause freezes playing controls`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(1_000L), PlayerAutoHideEvent.Pause)
        assertTrue(state is PlayerAutoHideState.VisiblePaused)
        assertEquals(1_000L, (state as PlayerAutoHideState.VisiblePaused).elapsedMs)
    }

    @Test
    fun `pause while hidden stays hidden`() {
        val state = reduce(PlayerAutoHideState.Hidden, PlayerAutoHideEvent.Pause)
        assertTrue(state is PlayerAutoHideState.Hidden)
    }

    @Test
    fun `resume restarts countdown from zero`() {
        val state = reduce(PlayerAutoHideState.VisiblePaused(1_000L), PlayerAutoHideEvent.Resume)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(0L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `complete enters ended and freezes`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(2_000L), PlayerAutoHideEvent.Complete)
        assertTrue(state is PlayerAutoHideState.Ended)
        assertEquals(0L, (state as PlayerAutoHideState.Ended).elapsedMs)
    }

    // —— 六类边界拒绝 ——

    @Test
    fun `zero hide duration rejected`() {
        val reason = rejectedReason(
            reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, 100L, 0L),
        )
        assertTrue(reason is PlayerAutoHideRejectReason.NonPositiveHideDuration)
    }

    @Test
    fun `negative hide duration rejected`() {
        val reason = rejectedReason(
            reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, 100L, -1L),
        )
        assertTrue(reason is PlayerAutoHideRejectReason.NonPositiveHideDuration)
    }

    @Test
    fun `elapsed beyond two times duration rejected`() {
        val reason = rejectedReason(
            reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, STALE_BOUND + 1L),
        )
        assertTrue(reason is PlayerAutoHideRejectReason.ElapsedBeyondStaleWindow)
    }

    @Test
    fun `elapsed at exactly two times duration passes stale gate then hides`() {
        val state = reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, STALE_BOUND)
        assertTrue(state is PlayerAutoHideState.Hidden)
    }

    @Test
    fun `non monotonic elapsed regression rejected`() {
        val reason = rejectedReason(
            reduce(PlayerAutoHideState.VisiblePlaying(2_000L), PlayerAutoHideEvent.Tick, 1_000L),
        )
        assertTrue(reason is PlayerAutoHideRejectReason.NonMonotonicElapsed)
    }

    @Test
    fun `negative elapsed rejected`() {
        val reason = rejectedReason(
            reduce(PlayerAutoHideState.VisiblePlaying(0L), PlayerAutoHideEvent.Tick, -1L),
        )
        assertTrue(reason is PlayerAutoHideRejectReason.NonMonotonicElapsed)
    }

    // —— 序列与常量 ——

    @Test
    fun `sequence summon then tick hides after duration`() {
        var state: PlayerAutoHideState = PlayerAutoHideState.Hidden
        state = reduce(state, PlayerAutoHideEvent.Summon)
        state = reduce(state, PlayerAutoHideEvent.Tick, HIDE)
        assertTrue(state is PlayerAutoHideState.Hidden)
    }

    @Test
    fun `drag then tick then drag end keeps frozen baseline`() {
        var state: PlayerAutoHideState = PlayerAutoHideState.VisiblePlaying(1_000L)
        state = reduce(state, PlayerAutoHideEvent.DragStart)
        state = reduce(state, PlayerAutoHideEvent.Tick, 4_000L)
        state = reduce(state, PlayerAutoHideEvent.DragEnd)
        assertTrue(state is PlayerAutoHideState.VisiblePlaying)
        assertEquals(1_000L, (state as PlayerAutoHideState.VisiblePlaying).elapsedMs)
    }

    @Test
    fun `default policy constants are positive and multiplier is two`() {
        assertTrue(PlayerAutoHidePolicy.HIDE_DURATION_MS > 0L)
        assertEquals(2, PlayerAutoHidePolicy.STALE_ELAPSED_MULTIPLIER)
    }
}
