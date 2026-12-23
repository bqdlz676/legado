package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureswipe2.Swipe2Direction
import io.legado.app.core.host.gestureswipe2.Swipe2Mark
import io.legado.app.core.host.gestureswipe2.Swipe2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Gestureswipe2Bridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：可见结论仍走 app 既有主轴分类；core 位移 / 速度作并行观测。
 * ② 确实走 core：轨迹经桥进入 core Host，方向 / 位移 / 速度 / 有效标记可观测。
 * ③ 差异边界：位移取 max(|dx|,|dy|)；速度 px/s 整数截断；时长非正拒收落 Failed。
 */
class Gestureswipe2BridgeTest {

    private fun bridge() = Gestureswipe2Bridge()

    @Test
    fun `横向轨迹进入 core 后方向位移速度可观测`() {
        val b = bridge()
        b.track(
            startX = 0, startY = 0, startMs = 0L,
            endX = 40, endY = 0, endMs = 100L,
        )
        assertEquals(Swipe2Direction.RIGHT, b.direction())
        assertEquals(40, b.state().displacementPx)
        assertTrue(b.state().velocityPxPerSec >= 300)
        assertTrue(b.state().effective)
        assertEquals(Swipe2Mark.PLAIN, b.lastMark())
        assertEquals(Swipe2Stage.Ready, b.stage())
    }

    @Test
    fun `位移不足阈值记短位移并落降级态`() {
        val b = bridge()
        b.track(
            startX = 0, startY = 0, startMs = 0L,
            endX = 10, endY = 0, endMs = 100L,
        )
        assertFalse(b.state().effective)
        assertEquals(Swipe2Mark.SHORT_DISPLACEMENT, b.lastMark())
        assertEquals(Swipe2Stage.Degraded, b.stage())
    }

    @Test
    fun `时长非正被拒收落 Failed`() {
        val b = bridge()
        b.track(
            startX = 0, startY = 0, startMs = 100L,
            endX = 40, endY = 0, endMs = 100L,
        )
        assertEquals(Swipe2Stage.Failed, b.stage())
        assertEquals(Swipe2Mark.INVALID, b.lastMark())
        assertEquals(1, b.stats().invalidCount)
    }
}
