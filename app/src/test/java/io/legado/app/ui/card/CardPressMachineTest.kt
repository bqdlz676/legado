package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片点击与长按交互状态机单测（纯 JVM，不拉起 Compose / 平台手势运行时）。
 *
 * 覆盖：快速单击、长按触发、长按后抬起不触发点击、位移超容差取消、位移容差内点击、
 * 双击判定、双击窗口外不双击、长按阈值边界、双击窗口边界、非法坐标拒绝、负时长拒绝、
 * 幂等、双击链判定后清计时、滑出后回位仍取消、长按期间移动不转点击、拒绝留前快照、
 * 抬起间隔为负拒绝、阈值前保持按压中、乱序抬起不改空闲、容差边界贴边点击。
 * 样例全部为合成数值，无系统时钟、无网络、无真实手势事件。
 */
class CardPressMachineTest {

    private fun point(x: Float = 0f, y: Float = 0f) = PressPoint(x, y)

    private fun down(state: CardPressState, x: Float = 0f, y: Float = 0f, now: Long = 0L) =
        CardPressMachine.reduce(state, CardPressEvent.PressDown(point(x, y), now))

    private fun move(state: CardPressState, x: Float, y: Float, now: Long) =
        CardPressMachine.reduce(state, CardPressEvent.Move(point(x, y), now))

    private fun up(state: CardPressState, x: Float = 0f, y: Float = 0f, now: Long) =
        CardPressMachine.reduce(state, CardPressEvent.PressUp(point(x, y), now))

    private fun tick(state: CardPressState, now: Long) =
        CardPressMachine.reduce(state, CardPressEvent.Tick(now))

    // ─────────────────────────── 主路径：单击 / 长按 / 取消 ───────────────────────────

    @Test
    fun `quick tap within tolerance completes as single tap`() {
        var s: CardPressState = CardPressState.Initial
        s = down(s, now = 0L)
        s = up(s, now = 80L)
        val tap = s as CardPressState.TapCompleted
        assertFalse(tap.isDoubleTap)
        assertEquals(80L, tap.completedAtMillis)
    }

    @Test
    fun `hold beyond long press timeout triggers long press`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = tick(s, now = 500L)
        val longPress = s as CardPressState.LongPressTriggered
        assertEquals(500L, longPress.heldMillis)
    }

    @Test
    fun `lift after long press settles idle without tap`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = tick(s, now = 500L)
        s = up(s, now = 600L)
        assertTrue(s is CardPressState.Idle)
        assertFalse(s is CardPressState.TapCompleted)
    }

    @Test
    fun `move beyond slip tolerance cancels press`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = move(s, x = 13f, y = 0f, now = 10L)
        val cancel = s as CardPressState.SlipCancelled
        assertTrue(cancel.movedDistance > CardPressState.SLIP_TOLERANCE_PX)
    }

    @Test
    fun `move within tolerance still taps on lift`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = move(s, x = 10f, y = 0f, now = 10L)
        s = up(s, x = 10f, y = 0f, now = 80L)
        val tap = s as CardPressState.TapCompleted
        assertFalse(tap.isDoubleTap)
    }

    // ─────────────────────────── 双击：窗口内 / 窗口外 / 清计时 ───────────────────────────

    @Test
    fun `two taps inside window judge double tap`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = up(s, now = 60L)
        s = down(s, now = 180L)
        s = up(s, now = 240L)
        val tap = s as CardPressState.TapCompleted
        assertTrue(tap.isDoubleTap)
    }

    @Test
    fun `two taps outside window stay single taps`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = up(s, now = 60L)
        s = down(s, now = 380L)
        s = up(s, now = 440L)
        val tap = s as CardPressState.TapCompleted
        assertFalse(tap.isDoubleTap)
    }

    @Test
    fun `double tap window boundary at three hundred is not double`() {
        // 间隔恰为 300ms：严格小于窗口才算双击，临界相等放行单击。
        var outside = down(CardPressState.Initial, now = 0L)
        outside = up(outside, now = 60L)
        outside = down(outside, now = 300L)
        outside = up(outside, now = 360L)
        assertFalse((outside as CardPressState.TapCompleted).isDoubleTap)

        // 间隔 299ms：落在窗口内，判双击。
        var inside = down(CardPressState.Initial, now = 0L)
        inside = up(inside, now = 60L)
        inside = down(inside, now = 299L)
        inside = up(inside, now = 359L)
        assertTrue((inside as CardPressState.TapCompleted).isDoubleTap)
    }

    @Test
    fun `third tap after double does not chain into another double`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = up(s, now = 60L)
        s = down(s, now = 180L)
        s = up(s, now = 240L)
        assertTrue((s as CardPressState.TapCompleted).isDoubleTap)
        // 双击判定后计时基准清零：第三次点击即便间隔很近也不沿双击链连判。
        s = down(s, now = 300L)
        s = up(s, now = 340L)
        assertFalse((s as CardPressState.TapCompleted).isDoubleTap)
    }

    // ─────────────────────────── 阈值边界 ───────────────────────────

    @Test
    fun `long press threshold boundary at five hundred triggers`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = tick(s, now = 499L)
        assertTrue(s is CardPressState.Pressing)
        s = tick(s, now = 500L)
        val longPress = s as CardPressState.LongPressTriggered
        assertEquals(500L, longPress.heldMillis)
    }

    @Test
    fun `tick before threshold keeps pressing`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = tick(s, now = 300L)
        assertTrue(s is CardPressState.Pressing)
    }

    @Test
    fun `distance exactly at tolerance still counts as tap`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = move(s, x = 12f, y = 0f, now = 10L)
        s = up(s, x = 12f, y = 0f, now = 80L)
        assertTrue(s is CardPressState.TapCompleted)
    }

    // ─────────────────────────── 取消与长按互斥 ───────────────────────────

    @Test
    fun `slip out then return to origin stays cancelled`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = move(s, x = 13f, y = 0f, now = 10L)
        s = move(s, x = 0f, y = 0f, now = 20L)
        assertTrue(s is CardPressState.SlipCancelled)
    }

    @Test
    fun `move after long press stays long press without tap`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = tick(s, now = 500L)
        s = move(s, x = 30f, y = 0f, now = 520L)
        assertTrue(s is CardPressState.LongPressTriggered)
    }

    // ─────────────────────────── 拒绝边界与幂等 ───────────────────────────

    @Test
    fun `illegal coordinate is rejected with reason`() {
        val rejected = CardPressMachine.reduce(
            CardPressState.Initial,
            CardPressEvent.PressDown(PressPoint(Float.NaN, 0f), 0L),
        )
        val result = rejected as CardPressState.Rejected
        assertEquals(PressRejectReason.ILLEGAL_COORDINATE, result.reason)
        assertTrue(result.stateBefore is CardPressState.Idle)
    }

    @Test
    fun `negative timestamp is rejected as negative duration`() {
        val rejected = CardPressMachine.reduce(
            CardPressState.Initial,
            CardPressEvent.PressDown(point(), now = -1L),
        )
        val result = rejected as CardPressState.Rejected
        assertEquals(PressRejectReason.NEGATIVE_DURATION, result.reason)
    }

    @Test
    fun `negative elapsed on lift is rejected`() {
        var s = down(CardPressState.Initial, now = 100L)
        val rejected = up(s, now = 50L)
        val result = rejected as CardPressState.Rejected
        assertEquals(PressRejectReason.NEGATIVE_DURATION, result.reason)
    }

    @Test
    fun `rejected event preserves state before snapshot`() {
        var s = down(CardPressState.Initial, now = 0L)
        s = move(s, x = 5f, y = 0f, now = 10L)
        val pressing = s as CardPressState.Pressing
        val rejected = move(s, x = Float.NaN, y = 0f, now = 20L)
        val result = rejected as CardPressState.Rejected
        assertEquals(PressRejectReason.ILLEGAL_COORDINATE, result.reason)
        assertEquals(pressing, result.stateBefore)
    }

    @Test
    fun `same input reduces idempotently`() {
        val event = CardPressEvent.PressDown(point(), 0L)
        val first = CardPressMachine.reduce(CardPressState.Initial, event)
        val second = CardPressMachine.reduce(CardPressState.Initial, event)
        assertEquals(first, second)

        val invalid = CardPressEvent.PressDown(PressPoint(Float.POSITIVE_INFINITY, 0f), 0L)
        val rejected = CardPressMachine.reduce(CardPressState.Initial, invalid)
        val again = CardPressMachine.reduce(rejected, invalid)
        assertEquals(rejected, again)
    }

    @Test
    fun `lift without press leaves idle unchanged`() {
        val s = up(CardPressState.Initial, now = 10L)
        assertTrue(s is CardPressState.Idle)
        assertEquals(0L, (s as CardPressState.Idle).lastTapAtMillis)
    }
}
