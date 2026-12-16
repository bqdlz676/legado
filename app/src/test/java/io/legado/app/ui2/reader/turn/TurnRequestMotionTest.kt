package io.legado.app.ui2.reader.turn

import io.legado.app.ui.components.ComponentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页请求单测：方向派生、进度 0..1 夹取、翻页过渡时长取全局 400ms 档。
 *
 * 断言全部指向真实常量（[ComponentPalette.DURATION_TURN] / [TurnScheduler.TURN_DURATION_MS]），
 * 不写字面量副本；进度边界 0 / 1 与越界夹取逐例钉死。
 */
class TurnRequestMotionTest {

    private val scheduler = TurnScheduler()

    @Test
    fun `adjacent next carries Next direction and turn duration`() {
        val request = scheduler.request(to = 1, current = 0, total = 10)
        assertTrue(request.animated)
        assertEquals(TurnDirection.Next, request.direction)
        assertEquals(ComponentPalette.DURATION_TURN, request.durationMs)
        assertEquals(TurnScheduler.TURN_DURATION_MS, request.durationMs)
        assertEquals(0f, request.progress, 1e-6f)
    }

    @Test
    fun `adjacent prev carries Prev direction`() {
        val request = scheduler.request(to = 2, current = 3, total = 10)
        assertTrue(request.animated)
        assertEquals(TurnDirection.Prev, request.direction)
    }

    @Test
    fun `same page carries None direction and zero duration`() {
        val request = scheduler.request(to = 4, current = 4, total = 10)
        assertFalse(request.animated)
        assertEquals(TurnDirection.None, request.direction)
        assertEquals(0, request.durationMs)
    }

    @Test
    fun `progress clamps to lower bound zero`() {
        val request = TurnRequest(
            from = 0,
            to = 1,
            animated = true,
            durationMs = ComponentPalette.DURATION_TURN,
            direction = TurnDirection.Next,
            progress = -0.5f,
        )
        assertEquals(0f, request.progressInRange(), 1e-6f)
        assertEquals(0f, TurnRequest(0, 1, true, 400, TurnDirection.Next, 0f).progressInRange(), 1e-6f)
    }

    @Test
    fun `progress clamps to upper bound one`() {
        val request = TurnRequest(
            from = 0,
            to = 1,
            animated = true,
            durationMs = ComponentPalette.DURATION_TURN,
            direction = TurnDirection.Next,
            progress = 1.5f,
        )
        assertEquals(1f, request.progressInRange(), 1e-6f)
        assertEquals(1f, TurnRequest(0, 1, true, 400, TurnDirection.Next, 1f).progressInRange(), 1e-6f)
    }

    @Test
    fun `non finite progress falls back to zero`() {
        val request = TurnRequest(
            from = 0,
            to = 1,
            animated = true,
            durationMs = ComponentPalette.DURATION_TURN,
            direction = TurnDirection.Next,
            progress = Float.NaN,
        )
        assertEquals(0f, request.progressInRange(), 1e-6f)
    }
}
