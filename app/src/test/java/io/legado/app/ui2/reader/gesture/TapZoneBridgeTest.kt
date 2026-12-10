package io.legado.app.ui2.reader.gesture

import io.legado.app.core.host.tapzone.TapMark
import io.legado.app.core.host.tapzone.TapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TapZoneBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：三带可见结论仍按 app 既有 edgeRatio 口径；core 九宫判定作并行观测。
 * ② 确实走 core：点击经桥进入 core Host，分区 / 挂起 / 双击计数可观测。
 * ③ 差异边界：零尺寸拒收；非法配置回落默认；300ms 窗口内同区二次点击判双击。
 */
class TapZoneBridgeTest {

    private fun bridge() = TapZoneBridge()

    @Test
    fun `左带点击映射回 app 左区并挂起待确认`() {
        val b = bridge()
        b.setConfig(0.3f)
        b.tap(x = 10f, y = 50f, w = 100f, h = 100f, atMs = 0L)
        assertEquals(TapZone.Left, b.appZone())
        assertTrue(b.pending())
        assertEquals(TapMark.PENDING, b.lastMark())
        assertEquals(TapStage.Ready, b.stage())
    }

    @Test
    fun `窗口内同区二次点击判双击并消费挂起`() {
        val b = bridge()
        b.setConfig(0.3f)
        b.tap(x = 10f, y = 50f, w = 100f, h = 100f, atMs = 0L)
        b.tap(x = 12f, y = 50f, w = 100f, h = 100f, atMs = 200L)
        assertEquals(TapMark.DOUBLED, b.lastMark())
        assertFalse(b.pending())
        assertEquals(1, b.stats().doubledCount)
    }

    @Test
    fun `零尺寸点击被拒收落空闲态`() {
        val b = bridge()
        b.setConfig(0.3f)
        b.tap(x = 10f, y = 50f, w = 0f, h = 100f, atMs = 0L)
        assertEquals(TapMark.REJECTED, b.lastMark())
        assertEquals(TapStage.Empty, b.stage())
        assertNull(b.appZone())
    }

    @Test
    fun `非法配置回落默认并计 invalid`() {
        val b = bridge()
        b.setConfig(0.9f)
        assertEquals(TapMark.INVALID, b.lastMark())
        assertEquals(TapStage.Degraded, b.stage())
        assertEquals(1, b.stats().invalidCount)
    }
}
