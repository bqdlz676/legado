package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全屏与横竖屏切换状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：进全屏转横、退全屏回竖、锁定忽略传感器、锁定态显式按钮生效、窗内抖动抑制、窗口边界
 * （599ms 抑制 / 600ms 受理）、同态幂等、标记态目标拒绝、重复输入幂等、在途请求抑制、连续进出、
 * 内嵌横屏可达、双次传感器同向、超窗回切、抑制态不吞显式按钮、锁定后解锁恢复传感器、非法组合拒绝、
 * 已在全屏 / 已在内嵌的重复进出保持。断言全部针对真实归并结果。
 */
class FullscreenMachineTest {

    private val machine = FullscreenMachine

    /** 构造一个稳态夹具；默认未锁定、时间戳 0。 */
    private fun stable(
        screen: ScreenState,
        locked: Boolean = false,
        lastChangeAtMs: Long = 0L,
    ): FullscreenState.Stable = FullscreenState.Stable(screen, locked, lastChangeAtMs)

    /** 推进在途切换到落地稳态。 */
    private fun settle(state: FullscreenState, atMs: Long): FullscreenState =
        machine.reduce(state, FullscreenEvent.TransitionComplete(atMs)).next

    @Test
    fun `enterFullscreen_defaultsToFullscreenLandscape`() {
        val result = machine.reduce(
            machine.initial(),
            FullscreenEvent.EnterFullscreen(EventSource.BUTTON, 0L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.EMBEDDED_PORTRAIT, transitioning.from)
        assertEquals(ScreenState.FULLSCREEN_LANDSCAPE, transitioning.to)
        assertEquals(
            FullscreenAction.ApplyLayout(ScreenState.FULLSCREEN_LANDSCAPE),
            result.action,
        )
    }

    @Test
    fun `exitFullscreen_backToEmbeddedPortrait`() {
        val result = machine.reduce(
            stable(ScreenState.FULLSCREEN_LANDSCAPE),
            FullscreenEvent.ExitFullscreen(EventSource.BUTTON, 1_000L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.EMBEDDED_PORTRAIT, transitioning.to)
        assertEquals(
            FullscreenAction.ApplyLayout(ScreenState.EMBEDDED_PORTRAIT),
            result.action,
        )
    }

    @Test
    fun `lockedState_ignoresSensorRotation`() {
        val locked = stable(ScreenState.FULLSCREEN_LANDSCAPE, locked = true, lastChangeAtMs = 500L)
        val result = machine.reduce(
            locked,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 600L),
        )
        assertEquals(locked, result.next)
        assertTrue(result.action is FullscreenAction.Suppressed)
        assertTrue(
            (result.action as FullscreenAction.Suppressed).reason
                is SuppressReason.LockedSensorIgnored,
        )
    }

    @Test
    fun `lockedState_explicitButtonOrientationAccepted`() {
        val locked = stable(ScreenState.FULLSCREEN_LANDSCAPE, locked = true, lastChangeAtMs = 500L)
        val result = machine.reduce(
            locked,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.BUTTON, 600L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.FULLSCREEN_PORTRAIT, transitioning.to)
    }

    @Test
    fun `sensorJitter_withinWindow_reverseSuppressed`() {
        val state = stable(ScreenState.FULLSCREEN_LANDSCAPE, lastChangeAtMs = 1_000L)
        val result = machine.reduce(
            state,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 1_300L),
        )
        val suppressing = result.next as FullscreenState.Suppressing
        assertEquals(ScreenState.FULLSCREEN_LANDSCAPE, suppressing.retained)
        assertEquals(Orientation.PORTRAIT, suppressing.pending)
        val reason = result.action as FullscreenAction.Suppressed
        assertTrue(reason.reason is SuppressReason.JitterReverse)
    }

    @Test
    fun `jitterBoundary_599msInsideWindow_stillSuppressed`() {
        val state = stable(ScreenState.FULLSCREEN_LANDSCAPE, lastChangeAtMs = 1_000L)
        val result = machine.reduce(
            state,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 1_599L),
        )
        assertTrue(result.next is FullscreenState.Suppressing)
    }

    @Test
    fun `jitterBoundary_600msAtWindow_accepted`() {
        val state = stable(ScreenState.FULLSCREEN_LANDSCAPE, lastChangeAtMs = 1_000L)
        val result = machine.reduce(
            state,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 1_600L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.FULLSCREEN_PORTRAIT, transitioning.to)
    }

    @Test
    fun `sameStateRequest_returnsStableNoRepeatSwitch`() {
        val state = stable(ScreenState.EMBEDDED_PORTRAIT)
        val result = machine.reduce(
            state,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 10L),
        )
        assertEquals(state, result.next)
        assertEquals(FullscreenAction.Keep, result.action)
    }

    @Test
    fun `invalidTarget_lockedCurrent_rejected`() {
        val state = stable(ScreenState.EMBEDDED_PORTRAIT)
        val result = machine.reduce(
            state,
            FullscreenEvent.RequestLayout(ScreenState.LOCKED_CURRENT, EventSource.BUTTON, 0L),
        )
        val rejected = result.next as FullscreenState.Rejected
        assertTrue(rejected.reason is FullscreenRejectReason.InvalidTarget)
        assertEquals(ScreenState.EMBEDDED_PORTRAIT, rejected.screen)
        assertTrue(result.action is FullscreenAction.Rejected)
    }

    @Test
    fun `repeatedSameInput_isIdempotent`() {
        val state = stable(ScreenState.EMBEDDED_PORTRAIT)
        val event = FullscreenEvent.EnterFullscreen(EventSource.BUTTON, 0L)
        val first = machine.reduce(state, event)
        val second = machine.reduce(state, event)
        assertEquals(first.next, second.next)
        assertEquals(first.action, second.action)
    }

    @Test
    fun `duringTransition_newRequest_suppressed`() {
        val transitioning = FullscreenState.Transitioning(
            from = ScreenState.EMBEDDED_PORTRAIT,
            to = ScreenState.FULLSCREEN_LANDSCAPE,
            source = EventSource.BUTTON,
            startedAtMs = 0L,
            locked = false,
        )
        val result = machine.reduce(
            transitioning,
            FullscreenEvent.EnterFullscreen(EventSource.BUTTON, 50L),
        )
        assertEquals(transitioning, result.next)
        val reason = result.action as FullscreenAction.Suppressed
        assertTrue(reason.reason is SuppressReason.DuringTransition)
    }

    @Test
    fun `consecutiveEnterExit_roundTripEndsEmbeddedPortrait`() {
        var state: FullscreenState = machine.initial()
        state = settle(machine.reduce(state, FullscreenEvent.EnterFullscreen(EventSource.BUTTON, 0L)).next, 0L)
        state = settle(machine.reduce(state, FullscreenEvent.ExitFullscreen(EventSource.BUTTON, 100L)).next, 100L)
        state = settle(machine.reduce(state, FullscreenEvent.EnterFullscreen(EventSource.BUTTON, 200L)).next, 200L)
        state = settle(machine.reduce(state, FullscreenEvent.ExitFullscreen(EventSource.BUTTON, 300L)).next, 300L)
        val settled = state as FullscreenState.Stable
        assertEquals(ScreenState.EMBEDDED_PORTRAIT, settled.screen)
        assertFalse(settled.locked)
    }

    @Test
    fun `embeddedLandscape_isReachableByOrient`() {
        val state = stable(ScreenState.EMBEDDED_PORTRAIT)
        val result = machine.reduce(
            state,
            FullscreenEvent.Orient(Orientation.LANDSCAPE, EventSource.BUTTON, 0L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.EMBEDDED_LANDSCAPE, transitioning.to)
    }

    @Test
    fun `doubleSensorSameDirection_secondIsIdempotentKeep`() {
        val first = machine.reduce(
            machine.initial(),
            FullscreenEvent.Orient(Orientation.LANDSCAPE, EventSource.SENSOR, 0L),
        )
        val settled = settle(first.next, 0L)
        val second = machine.reduce(
            settled,
            FullscreenEvent.Orient(Orientation.LANDSCAPE, EventSource.SENSOR, 100L),
        )
        assertEquals(settled, second.next)
        assertEquals(FullscreenAction.Keep, second.action)
    }

    @Test
    fun `afterSuppression_pastWindow_cutsBack`() {
        val suppressing = FullscreenState.Suppressing(
            retained = ScreenState.FULLSCREEN_LANDSCAPE,
            pending = Orientation.PORTRAIT,
            suppressedAtMs = 1_000L,
            source = EventSource.SENSOR,
            locked = false,
        )
        val result = machine.reduce(
            suppressing,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 1_700L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.FULLSCREEN_PORTRAIT, transitioning.to)
    }

    @Test
    fun `explicitButton_notSwallowedBySuppression`() {
        val suppressing = FullscreenState.Suppressing(
            retained = ScreenState.EMBEDDED_PORTRAIT,
            pending = Orientation.LANDSCAPE,
            suppressedAtMs = 1_000L,
            source = EventSource.SENSOR,
            locked = false,
        )
        val result = machine.reduce(
            suppressing,
            FullscreenEvent.EnterFullscreen(EventSource.BUTTON, 1_200L),
        )
        val transitioning = result.next as FullscreenState.Transitioning
        assertEquals(ScreenState.FULLSCREEN_LANDSCAPE, transitioning.to)
    }

    @Test
    fun `lockThenUnlock_restoresSensorFollowing`() {
        val locked = machine.reduce(
            stable(ScreenState.FULLSCREEN_LANDSCAPE, lastChangeAtMs = 0L),
            FullscreenEvent.Lock(EventSource.BUTTON, 0L),
        ).next as FullscreenState.Stable
        assertTrue(locked.locked)
        val unlocked = machine.reduce(
            locked,
            FullscreenEvent.Unlock(EventSource.BUTTON, 10L),
        ).next as FullscreenState.Stable
        assertFalse(unlocked.locked)
        val result = machine.reduce(
            unlocked,
            FullscreenEvent.Orient(Orientation.PORTRAIT, EventSource.SENSOR, 1_000L),
        )
        assertTrue(result.next is FullscreenState.Transitioning)
    }

    @Test
    fun `illegalCombo_markerStateAsSource_rejected`() {
        val marker = stable(ScreenState.LOCKED_CURRENT)
        val result = machine.reduce(
            marker,
            FullscreenEvent.RequestLayout(ScreenState.FULLSCREEN_LANDSCAPE, EventSource.BUTTON, 0L),
        )
        val rejected = result.next as FullscreenState.Rejected
        assertTrue(rejected.reason is FullscreenRejectReason.IllegalCombo)
    }

    @Test
    fun `enterFullscreenAlreadyFullscreen_kept`() {
        val state = stable(ScreenState.FULLSCREEN_PORTRAIT)
        val result = machine.reduce(
            state,
            FullscreenEvent.EnterFullscreen(EventSource.GESTURE, 0L),
        )
        assertEquals(state, result.next)
        assertEquals(FullscreenAction.Keep, result.action)
    }

    @Test
    fun `exitFullscreenAlreadyEmbedded_kept`() {
        val state = stable(ScreenState.EMBEDDED_LANDSCAPE)
        val result = machine.reduce(
            state,
            FullscreenEvent.ExitFullscreen(EventSource.GESTURE, 0L),
        )
        assertEquals(state, result.next)
        assertEquals(FullscreenAction.Keep, result.action)
    }

    @Test
    fun `lockWhenAlreadyLocked_isIdempotent`() {
        val locked = stable(ScreenState.EMBEDDED_PORTRAIT, locked = true)
        val result = machine.reduce(
            locked,
            FullscreenEvent.Lock(EventSource.BUTTON, 0L),
        )
        assertEquals(locked, result.next)
        assertEquals(FullscreenAction.Keep, result.action)
    }

    @Test
    fun `sensorWithinWindowSameOrientation_isKeepNotSuppressed`() {
        val state = stable(ScreenState.EMBEDDED_LANDSCAPE, lastChangeAtMs = 1_000L)
        val result = machine.reduce(
            state,
            FullscreenEvent.Orient(Orientation.LANDSCAPE, EventSource.SENSOR, 1_200L),
        )
        assertEquals(state, result.next)
        assertEquals(FullscreenAction.Keep, result.action)
    }
}
