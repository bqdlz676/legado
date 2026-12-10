package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gesturetap.TapDecision
import io.legado.app.core.host.gesturetap.TapMark
import io.legado.app.core.host.gesturetap.TapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GesturetapBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：点中字优先 / 长按进选择的既有路由口径不变；core 判定作并行观测。
 * ② 确实走 core：按下 / 抬起经桥进入 core Host，结论 / 时长 / 容差位移可观测。
 * ③ 差异边界：越容差记抖动忽略；时长达标记长按；乱序抬起拒收。
 */
class GesturetapBridgeTest {

    private fun bridge() = GesturetapBridge()

    @Test
    fun `容差内时长达标判长按`() {
        val b = bridge()
        b.down(0, 0, 0L)
        b.up(0, 0, 500L)
        assertEquals(TapDecision.LONG_PRESS, b.decision())
        assertEquals(TapMark.LONG_PRESS, b.lastMark())
        assertEquals(TapStage.Ready, b.stage())
    }

    @Test
    fun `容差内时长不足判点击`() {
        val b = bridge()
        b.down(0, 0, 0L)
        b.up(0, 0, 100L)
        assertEquals(TapDecision.TAP, b.decision())
        assertEquals(TapMark.TAP, b.lastMark())
        assertEquals(100L, b.state().durationMs)
    }

    @Test
    fun `位移越容差判抖动忽略并落降级态`() {
        val b = bridge()
        b.down(0, 0, 0L)
        b.up(20, 0, 100L)
        assertEquals(TapDecision.JITTER_IGNORED, b.decision())
        assertEquals(TapMark.JITTER, b.lastMark())
        assertEquals(TapStage.Degraded, b.stage())
        assertTrue(b.stats().clampedCount >= 1)
    }

    @Test
    fun `无配对按下的抬起被拒收`() {
        val b = bridge()
        b.up(0, 0, 100L)
        assertEquals(TapMark.REJECTED, b.lastMark())
        assertEquals(1, b.stats().rejectedCount)
    }
}
