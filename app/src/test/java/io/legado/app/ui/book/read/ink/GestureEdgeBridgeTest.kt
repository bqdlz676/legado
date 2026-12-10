package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gestureedge.EdgeMark
import io.legado.app.core.host.gestureedge.EdgeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GestureEdgeBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：边缘带宽度仍按既有比例 [InkTokens.EDGE_FRACTION] 折算 px，不换固定 px。
 * ② 确实走 core：探测经桥进入 core Host，四向命中 / 冲突标记与 stats 可观测。
 * ③ 差异边界：屏内区间 [0,width)/[0,height)；越屏落点拒收；正中落点不命中缘带。
 */
class GestureEdgeBridgeTest {

    private fun bridge() = GestureEdgeBridge()

    @Test
    fun `边缘宽度按既有五分之一比例折算 px`() {
        val b = bridge()
        b.configure(100, 200)
        b.probe(5f, 100f)
        assertTrue(b.state().inLeftEdge)
        // core 冲突口径：命中缘条带且落点落在阅读矩形内即记 readingConflict。
        // edgePx=round(100×1/5)=20，x=5<20 命中左缘；5∈[0,100]、100∈[0,200] 在阅读矩形内 →
        // readingConflict=true，标记 CONFLICT，finishedCount=1 → 落 Degraded（与 core 左缘单测一致）。
        assertEquals(EdgeStage.Degraded, b.stage())
        assertEquals(EdgeMark.CONFLICT, b.lastMark())
    }

    @Test
    fun `越屏落点被拒收并标记越出屏范围`() {
        val b = bridge()
        b.configure(100, 200)
        b.probe(150f, 100f)
        assertFalse(b.state().insideScreen)
        assertEquals(EdgeMark.OUT_OF_SCREEN, b.lastMark())
        assertEquals(1, b.stats().rejectedCount)
    }

    @Test
    fun `正中落点不命中缘带且标记常规`() {
        val b = bridge()
        b.configure(100, 200)
        b.probe(50f, 100f)
        assertFalse(b.state().inLeftEdge)
        assertFalse(b.state().inRightEdge)
        assertEquals(EdgeMark.PLAIN, b.lastMark())
    }
}
