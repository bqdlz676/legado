package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureswipe.SwipeDirection
import io.legado.app.core.host.gestureswipe.SwipeMark
import io.legado.app.core.host.gestureswipe.SwipeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GestureswipeBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：主轴 / 可见结论仍走 app 既有分类；core 距离 / 速度作并行观测。
 * ② 确实走 core：轨迹点经桥进入 core Host，方向 / 距离 / 速度 / 有效标记可观测。
 * ③ 差异边界：不足两点拒收；时长先判零；首末重合记 NONE。
 */
class GestureswipeBridgeTest {

    private fun bridge() = GestureswipeBridge()

    @Test
    fun `两点横向轨迹进入 core 后方向距离速度可观测`() {
        val b = bridge()
        b.addPoint(0, 0, 0L)
        b.addPoint(40, 0, 100L)
        b.analyze()
        assertEquals(SwipeDirection.RIGHT, b.direction())
        assertTrue(b.state().distancePx >= 30f)
        assertTrue(b.state().velocityPxPerMs >= 0f)
        assertTrue(b.state().effective)
        assertEquals(SwipeMark.SWIPE, b.lastMark())
        assertEquals(SwipeStage.Ready, b.stage())
    }

    @Test
    fun `轨迹点不足两次被拒收`() {
        val b = bridge()
        b.addPoint(0, 0, 0L)
        b.analyze()
        assertEquals(SwipeMark.REJECTED, b.lastMark())
        assertEquals(1, b.stats().rejectedCount)
    }

    @Test
    fun `首末重合记静止方向`() {
        val b = bridge()
        b.addPoint(10, 10, 0L)
        b.addPoint(10, 10, 50L)
        b.analyze()
        assertEquals(SwipeDirection.NONE, b.direction())
        assertEquals(0f, b.state().distancePx, 0.0001f)
    }
}
