package io.legado.app.ui.config.inspector

import io.legado.app.core.host.dimmask.DimmaskMark
import io.legado.app.core.host.dimmask.DimmaskStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 夜间遮罩预览桥单测：经 [DimmaskInspectorBridge] 回读 core `dimmask` 宿主的
 * 合成快照、收口态、处置标记与累计统计。公式手算：merged = sysDark + mask − sysDark·mask。
 */
class DimmaskInspectorBridgeTest {

    private val eps = 1e-4f

    @Test
    fun `fresh bridge is empty sentinel with zero mask`() {
        val bridge = DimmaskInspectorBridge()
        assertEquals(DimmaskStage.Empty, bridge.stage())
        assertEquals(0f, bridge.state().combinedAlpha, eps)
        assertFalse(bridge.state().floorKept)
        assertFalse(bridge.state().capped)
        assertEquals(0, bridge.stats().eventTotal)
    }

    @Test
    fun `system half dark and mask compose by union formula`() {
        val bridge = DimmaskInspectorBridge()
        bridge.setSystemBrightness(0.5f)
        bridge.setMaskAlpha(0.30f)

        // sysDark=0.5，mask=0.30：0.5 + 0.30 − 0.5·0.30 = 0.65。
        assertEquals(0.65f, bridge.state().combinedAlpha, eps)
        assertEquals(DimmaskStage.Ready, bridge.stage())
        // 桥确实被调：两条事件各收口一次，成功数 = 2。
        assertEquals(2, bridge.stats().eventTotal)
        assertEquals(2, bridge.stats().successCount)
    }

    @Test
    fun `full bright with no mask composes zero`() {
        val bridge = DimmaskInspectorBridge()
        bridge.setSystemBrightness(1f)
        bridge.setMaskAlpha(0f)

        assertEquals(0f, bridge.state().combinedAlpha, eps)
        assertFalse(bridge.state().floorKept)
        assertFalse(bridge.state().capped)
        assertEquals(DimmaskMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `out of range brightness clamps and degrades`() {
        val bridge = DimmaskInspectorBridge()
        bridge.setSystemBrightness(1.5f)

        assertEquals(1f, bridge.state().sysBrightness, eps)
        assertEquals(1, bridge.stats().clampedCount)
        assertEquals(DimmaskStage.Degraded, bridge.stage())
    }

    @Test
    fun `non finite brightness lands failed with reason`() {
        val bridge = DimmaskInspectorBridge()
        bridge.setSystemBrightness(Float.NaN)

        assertEquals(DimmaskStage.Failed, bridge.stage())
        assertNotNull(bridge.reason())
        assertEquals(1, bridge.stats().invalidCount)
    }

    @Test
    fun `dark plus heavy mask hits floor protection and cap`() {
        val bridge = DimmaskInspectorBridge()
        bridge.setSystemBrightness(0f)
        bridge.setMaskAlpha(1f)

        assertTrue(bridge.state().floorKept)
        assertTrue(bridge.state().capped)
        assertEquals(0.85f, bridge.state().combinedAlpha, eps)
        assertEquals(1, bridge.stats().floorHoldCount)
        assertEquals(1, bridge.stats().cappedCount)
    }

    @Test
    fun `reset returns to empty while stats persist`() {
        val bridge = DimmaskInspectorBridge()
        bridge.setSystemBrightness(0.5f)
        bridge.setMaskAlpha(0.3f)
        bridge.reset()

        assertEquals(DimmaskStage.Empty, bridge.stage())
        assertEquals(0f, bridge.state().combinedAlpha, eps)
        assertTrue(bridge.stats().eventTotal >= 1)
    }
}
