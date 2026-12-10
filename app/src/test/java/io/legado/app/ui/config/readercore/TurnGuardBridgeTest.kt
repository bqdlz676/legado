package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pageturn.TurnStage
import io.legado.app.ui.config.readercore.bridge.TurnGuardBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页守卫桥接缝单测：经 [TurnGuardBridge] 对 core 翻页状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：[canTurn] 保留既有布尔守卫口径（空目录 / 越界 / 同页拦截）；
 *  - 确实走 core：进度事件经桥进入 Host，百分比 / 剩余页 / 章内百分比 / 统计可观测；
 *  - 边界换算正确：负页号钳到 0 并记 CLAMPED，零目录落 Empty。
 */
class TurnGuardBridgeTest {

    @Test
    fun `app guard rejects empty directory out of range and same page`() {
        val bridge = TurnGuardBridge()
        assertFalse(bridge.canTurn(0, 0, 1))
        assertFalse(bridge.canTurn(10, -1, 3))
        assertFalse(bridge.canTurn(10, 2, 20))
        assertFalse(bridge.canTurn(10, 2, 2))
        assertTrue(bridge.canTurn(10, 2, 3))
    }

    @Test
    fun `core progress computes percent remaining and chapter percent`() {
        val bridge = TurnGuardBridge()
        bridge.progress(current = 3, total = 10, chapterOffset = 2, chapterTotal = 5, nowMs = 1000L)
        assertEquals(TurnStage.Ready, bridge.stage())
        assertEquals(30, bridge.snapshot().progressPercent)
        assertEquals(7, bridge.snapshot().remainingPages)
        assertEquals(40, bridge.snapshot().chapterPercent)
        assertFalse(bridge.snapshot().clamped)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 1)
    }

    @Test
    fun `negative current clamps to zero in core`() {
        val bridge = TurnGuardBridge()
        bridge.progress(current = -1, total = 10, chapterOffset = 2, chapterTotal = 5)
        assertTrue(bridge.snapshot().clamped)
        assertEquals(0, bridge.snapshot().progressPercent)
        assertEquals(1, bridge.stats().snapshot()["clampedCount"])
    }

    @Test
    fun `zero directory lands empty`() {
        val bridge = TurnGuardBridge()
        bridge.progress(current = 0, total = 0, chapterOffset = 0, chapterTotal = 0)
        assertEquals(TurnStage.Empty, bridge.stage())
        // core dispatch 每条事件先计 eventTotal+1，total=0 落 Empty 不回滚计数；一趟 Progress 后 eventTotal=1。
        assertEquals(1, bridge.stats().snapshot()["eventTotal"])
    }

    @Test
    fun `over range total clamps current to last page`() {
        val bridge = TurnGuardBridge()
        bridge.progress(current = 20, total = 10, chapterOffset = 9, chapterTotal = 10)
        assertTrue(bridge.snapshot().clamped)
        assertEquals(100, bridge.snapshot().progressPercent)
        assertEquals(0, bridge.snapshot().remainingPages)
    }
}
