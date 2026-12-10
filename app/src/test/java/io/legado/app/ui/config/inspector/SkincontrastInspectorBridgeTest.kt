package io.legado.app.ui.config.inspector

import io.legado.app.core.host.skincontrast.ContrastMark
import io.legado.app.core.host.skincontrast.ContrastStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对比度自检桥单测：经 [SkincontrastInspectorBridge] 回读 core `skincontrast` 宿主的
 * 收口态、处置标记与累计统计。断言均为 core 真实输出手算值，改坏行为即变红，不做子串放宽。
 */
class SkincontrastInspectorBridgeTest {

    private val black = 0x000000
    private val white = 0xFFFFFF
    private val eps = 1e-3f

    @Test
    fun `fresh bridge starts empty with no evaluations`() {
        val bridge = SkincontrastInspectorBridge()
        assertEquals(ContrastStage.Empty, bridge.stage())
        assertTrue(bridge.entries().isEmpty())
        assertEquals(0, bridge.stats().eventTotal)
        assertNull(bridge.entries().lastOrNull())
    }

    @Test
    fun `black on white passes threshold and reaches maximum ratio`() {
        val bridge = SkincontrastInspectorBridge()
        val entry = bridge.evaluate(black, white, 4.5f)
        if (entry == null) throw AssertionError("contrast entry must be present")

        assertEquals(21.0f, entry.ratio, eps)
        assertTrue(entry.passes)
        assertEquals(ContrastStage.Ready, bridge.stage())
        // 桥确实被调：事件总数 / 通过数 / 成功数随本次评估收口。
        assertEquals(1, bridge.stats().eventTotal)
        assertEquals(1, bridge.stats().passCount)
        assertEquals(1, bridge.stats().successCount)
    }

    @Test
    fun `identical colors drop ratio to one and fail`() {
        val bridge = SkincontrastInspectorBridge()
        val entry = bridge.evaluate(0x777777, 0x777777, 2f)
        if (entry == null) throw AssertionError("contrast entry must be present")

        assertEquals(1.0f, entry.ratio, eps)
        assertFalse(entry.passes)
        assertEquals(1, bridge.stats().failCount)
    }

    @Test
    fun `threshold above range clamps and degrades`() {
        val bridge = SkincontrastInspectorBridge()
        bridge.evaluate(black, white, 25f)

        assertEquals(ContrastStage.Degraded, bridge.stage())
        assertEquals(ContrastMark.THRESHOLD_CLAMPED, bridge.lastMark())
        assertEquals(1, bridge.stats().thresholdClampedCount)
        // 边界手算：黑/白亮度 0/1，对比比 (1+0.05)/(0+0.05) 在 Float32 下 ≈ 20.999998，
        // 未达到钳位后的门槛 21.0（ratio >= threshold 为严格比较），本趟记未达标，passCount=0。
        assertEquals(0, bridge.stats().passCount)
    }

    @Test
    fun `invalid packed color is rejected without appending entry`() {
        val bridge = SkincontrastInspectorBridge()
        val entry = bridge.evaluate(0x1FFFFFF, white, 4.5f)

        assertNull(entry)
        assertTrue(bridge.entries().isEmpty())
        assertEquals(ContrastMark.REJECTED, bridge.lastMark())
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(ContrastStage.Empty, bridge.stage())
    }

    @Test
    fun `nan threshold lands failed with reason`() {
        val bridge = SkincontrastInspectorBridge()
        bridge.evaluate(black, white, Float.NaN)

        assertEquals(ContrastStage.Failed, bridge.stage())
        assertTrue(bridge.reason().isNotBlank())
        assertEquals(1, bridge.stats().rejectedCount)
    }

    @Test
    fun `reset returns to empty while stats persist`() {
        val bridge = SkincontrastInspectorBridge()
        bridge.evaluate(black, white, 4.5f)
        bridge.reset()

        assertEquals(ContrastStage.Empty, bridge.stage())
        assertTrue(bridge.entries().isEmpty())
        // 复位不清累计统计。
        assertTrue(bridge.stats().eventTotal >= 1)
    }
}
