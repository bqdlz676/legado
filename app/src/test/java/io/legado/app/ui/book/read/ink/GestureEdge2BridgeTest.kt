package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureedge2.Edge2Mark
import io.legado.app.core.host.gestureedge2.Edge2Side
import io.legado.app.core.host.gestureedge2.Edge2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GestureEdge2Bridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：命中边由最近边内距裁决，阈值取构造缝注入的既有默认值。
 * ② 确实走 core：轨迹经桥进入 core Host，side / hit / dragRatio 与 stats 可观测。
 * ③ 差异边界：拖拽比例钳 [0,1000]；画布外坐标拒收落 Failed；近距错过记 NEAR_MISS。
 */
class GestureEdge2BridgeTest {

    private fun bridge() = GestureEdge2Bridge()

    @Test
    fun `起点贴左缘命中最近边并给内距`() {
        val b = bridge()
        b.observe(
            startX = 5, startY = 100,
            endX = 30, endY = 100,
            canvasW = 100, canvasH = 200,
        )
        assertEquals(Edge2Side.LEFT, b.side())
        assertTrue(b.state().hit)
        assertEquals(5, b.state().insetPx)
        assertTrue(b.state().dragRatio in 0..1000)
        assertEquals(Edge2Stage.Ready, b.stage())
    }

    @Test
    fun `画布外起点被拒收落 Failed`() {
        val b = bridge()
        b.observe(
            startX = 120, startY = 100,
            endX = 80, endY = 100,
            canvasW = 100, canvasH = 200,
        )
        assertEquals(Edge2Stage.Failed, b.stage())
        assertEquals(Edge2Mark.INVALID, b.lastMark())
        assertEquals(1, b.stats().invalidCount)
    }

    @Test
    fun `内距超阈值近距错过记 NEAR_MISS 并落降级态`() {
        val b = bridge()
        b.observe(
            startX = 50, startY = 100,
            endX = 60, endY = 100,
            canvasW = 100, canvasH = 200,
        )
        assertFalse(b.state().hit)
        assertEquals(Edge2Mark.NEAR_MISS, b.lastMark())
        assertEquals(Edge2Stage.Degraded, b.stage())
    }
}
