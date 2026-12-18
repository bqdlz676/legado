package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 沙盘手势仲裁单测（MAP-GESTURE-01）：纯 JVM，不引 Android / Compose 运行时。
 *
 * 覆盖五手势各一条：拖动旋转 / 双指缩放 / 点击选点 / 长按详情 / 边缘防误触；
 * 另覆盖边缘带不触发选点、拖与点同起点击胜出、阈值边界（301–399ms 死区 / ≥400ms 长按）、
 * 非法输入回落不崩。断言全部落到通道与标记 id，无 assume 跳过。
 */
class SandboxGestureArbiterTest {

    private val thresholds = SandboxGestureThresholds.DEFAULT.copy(edgePadPx = 24f)
    private val viewportW = 1000f
    private val viewportH = 1000f

    private fun input(
        x: Float = 500f,
        y: Float = 500f,
        pointerCount: Int = 1,
        elapsedMs: Long = 100L,
        dx: Float = 0f,
        dy: Float = 0f,
        hitMarkId: String? = "p_root",
    ) = SandboxGestureInput(
        x = x,
        y = y,
        width = viewportW,
        height = viewportH,
        pointerCount = pointerCount,
        elapsedMs = elapsedMs,
        dx = dx,
        dy = dy,
        hitMarkId = hitMarkId,
    )

    // ── 五手势 ──

    @Test
    fun `单指拖动超取消半径 判拖动旋转`() {
        val decision = SandboxGestureArbiter.resolve(
            input(dx = 30f, dy = 4f, elapsedMs = 120L),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.DRAG_ROTATE, decision.channel)
        assertNull(decision.markId)
    }

    @Test
    fun `双指采样 判双指缩放`() {
        val decision = SandboxGestureArbiter.resolve(
            input(pointerCount = 2, dx = 5f, dy = 5f),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.PINCH_ZOOM, decision.channel)
        assertNull(decision.markId)
    }

    @Test
    fun `短按命中标记 判点击选点并携带标记 id`() {
        val decision = SandboxGestureArbiter.resolve(
            input(elapsedMs = 120L, hitMarkId = "p_yihong"),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.TAP_SELECT, decision.channel)
        assertEquals("p_yihong", decision.markId)
    }

    @Test
    fun `长按静置命中标记 判长按详情并携带标记 id`() {
        val decision = SandboxGestureArbiter.resolve(
            input(elapsedMs = 400L, dx = 3f, dy = 2f, hitMarkId = "p_xiaoxiang"),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.LONG_PRESS_DETAIL, decision.channel)
        assertEquals("p_xiaoxiang", decision.markId)
    }

    @Test
    fun `四边边缘带触点 判防误触`() {
        val left = SandboxGestureArbiter.resolve(input(x = 24f, y = 500f), thresholds)
        val right = SandboxGestureArbiter.resolve(input(x = 976f, y = 500f), thresholds)
        val top = SandboxGestureArbiter.resolve(input(x = 500f, y = 24f), thresholds)
        val bottom = SandboxGestureArbiter.resolve(input(x = 500f, y = 976f), thresholds)
        assertEquals(SandboxGestureChannel.EDGE_GUARDED, left.channel)
        assertEquals(SandboxGestureChannel.EDGE_GUARDED, right.channel)
        assertEquals(SandboxGestureChannel.EDGE_GUARDED, top.channel)
        assertEquals(SandboxGestureChannel.EDGE_GUARDED, bottom.channel)
        assertNull(left.markId)
    }

    // ── 边缘带不触发选点 / 详情 ──

    @Test
    fun `边缘带内短按命中标记 不触发选点`() {
        val decision = SandboxGestureArbiter.resolve(
            input(x = 10f, y = 500f, hitMarkId = "p_root"),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.EDGE_GUARDED, decision.channel)
        assertNull(decision.markId)
    }

    @Test
    fun `边缘带内长按命中标记 不触发详情`() {
        val decision = SandboxGestureArbiter.resolve(
            input(x = 500f, y = 8f, elapsedMs = 400L, hitMarkId = "p_root"),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.EDGE_GUARDED, decision.channel)
        assertNull(decision.markId)
    }

    @Test
    fun `边缘带外侧触点 不被误拦`() {
        val decision = SandboxGestureArbiter.resolve(
            input(x = 25f, y = 500f, hitMarkId = "p_root"),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.TAP_SELECT, decision.channel)
    }

    // ── 冲突裁决：点击优先 ──

    @Test
    fun `拖与点同起 点击回调胜出`() {
        val first = SandboxGestureArbiter.winner(
            SandboxGestureChannel.TAP_SELECT,
            SandboxGestureChannel.DRAG_ROTATE,
        )
        val second = SandboxGestureArbiter.winner(
            SandboxGestureChannel.DRAG_ROTATE,
            SandboxGestureChannel.TAP_SELECT,
        )
        assertEquals(SandboxGestureChannel.TAP_SELECT, first)
        assertEquals(SandboxGestureChannel.TAP_SELECT, second)
    }

    // ── 阈值边界 ──

    @Test
    fun `短按上限内 仍判点击选点`() {
        val decision = SandboxGestureArbiter.resolve(input(elapsedMs = 300L), thresholds)
        assertEquals(SandboxGestureChannel.TAP_SELECT, decision.channel)
    }

    @Test
    fun `301 至 399 毫秒死区 两侧都不触发`() {
        val low = SandboxGestureArbiter.resolve(input(elapsedMs = 301L), thresholds)
        val high = SandboxGestureArbiter.resolve(input(elapsedMs = 399L), thresholds)
        assertEquals(SandboxGestureChannel.IGNORED, low.channel)
        assertEquals(SandboxGestureChannel.IGNORED, high.channel)
    }

    @Test
    fun `达到 400 毫秒 判长按详情`() {
        val decision = SandboxGestureArbiter.resolve(input(elapsedMs = 400L), thresholds)
        assertEquals(SandboxGestureChannel.LONG_PRESS_DETAIL, decision.channel)
    }

    @Test
    fun `长按后位移超出取消半径 作废长按转拖动`() {
        val decision = SandboxGestureArbiter.resolve(
            input(elapsedMs = 400L, dx = 20f, dy = 0f),
            thresholds,
        )
        assertEquals(SandboxGestureChannel.DRAG_ROTATE, decision.channel)
    }

    // ── 非法输入安全回落 ──

    @Test
    fun `非法尺寸 空坐标 负时长 零指针 回落忽略不崩`() {
        val zeroWidth = SandboxGestureArbiter.resolve(
            input().copy(width = 0f),
            thresholds,
        )
        val nanX = SandboxGestureArbiter.resolve(input(x = Float.NaN), thresholds)
        val negativeElapsed = SandboxGestureArbiter.resolve(input(elapsedMs = -1L), thresholds)
        val zeroPointer = SandboxGestureArbiter.resolve(input(pointerCount = 0), thresholds)
        assertEquals(SandboxGestureChannel.IGNORED, zeroWidth.channel)
        assertEquals(SandboxGestureChannel.IGNORED, nanX.channel)
        assertEquals(SandboxGestureChannel.IGNORED, negativeElapsed.channel)
        assertEquals(SandboxGestureChannel.IGNORED, zeroPointer.channel)
    }

    @Test
    fun `空地短按 忽略不选点`() {
        val decision = SandboxGestureArbiter.resolve(input(hitMarkId = null), thresholds)
        assertEquals(SandboxGestureChannel.IGNORED, decision.channel)
        assertNull(decision.markId)
    }

    @Test
    fun `边缘带几何判定 中心点不在带内`() {
        assertFalse(
            SandboxGestureArbiter.inEdgeBand(500f, 500f, viewportW, viewportH, 24f),
        )
        assertTrue(
            SandboxGestureArbiter.inEdgeBand(0f, 0f, viewportW, viewportH, 24f),
        )
        assertFalse(
            SandboxGestureArbiter.inEdgeBand(500f, 500f, 0f, viewportH, 24f),
        )
    }
}
