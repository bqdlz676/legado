package io.legado.app.ui.config.readercore

import io.legado.app.core.host.typeline2.Typeline2HostState
import io.legado.app.ui.config.readercore.bridge.TypeLineBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 字号 × 行距分行桥接缝单测：经 [TypeLineBridge] 对 core 分行状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：app sp 字号 / 浮点倍率经密度换算折 core px / 千分比；行高 / 段间距 /
 *    每页行数结果与 core 一致；
 *  - 确实走 core：评估事件经桥进入 Host，Ready / Degraded / Failed 计数可观测；
 *  - 边界换算正确：倍率夹到 core 合法区间，零字号落 Failed。
 */
class TypeLineBridgeTest {

    @Test
    fun `line height gap and lines per page match core arithmetic`() {
        val bridge = TypeLineBridge()
        bridge.evaluate(fontSp = 16f, lineHeightMultiplier = 1.5f,
            viewportHeightPx = 480, density = 1f, nowMs = 1000L)
        assertEquals(Typeline2HostState.Ready, bridge.hostState())
        assertEquals(16, bridge.latest().fontPx)
        assertEquals(1500, bridge.latest().ratioPerMille)
        assertEquals(24, bridge.latest().lineHeightPx)
        assertEquals(8, bridge.latest().paragraphGapPx)
        assertEquals(20, bridge.latest().linesPerPage)
        assertEquals(1, bridge.stats().snapshot()["readyCount"])
    }

    @Test
    fun `float multiplier is clamped into core per mille band`() {
        val bridge = TypeLineBridge()
        assertEquals(800, bridge.ratioPerMille(0.5f))
        assertEquals(2000, bridge.ratioPerMille(3.0f))
        assertEquals(1500, bridge.ratioPerMille(1.5f))
    }

    @Test
    fun `density converts sp to px`() {
        val bridge = TypeLineBridge()
        bridge.evaluate(fontSp = 16f, lineHeightMultiplier = 1.0f,
            viewportHeightPx = 640, density = 2f)
        assertEquals(32, bridge.latest().fontPx)
        assertEquals(32, bridge.latest().lineHeightPx)
        assertEquals(20, bridge.latest().linesPerPage)
    }

    @Test
    fun `zero font size lands failed`() {
        val bridge = TypeLineBridge()
        bridge.evaluate(fontSp = 0f, lineHeightMultiplier = 1.0f,
            viewportHeightPx = 480, density = 1f)
        assertEquals(Typeline2HostState.Failed, bridge.hostState())
        assertEquals(1, bridge.stats().snapshot()["failedCount"])
    }

    @Test
    fun `edge ratio band is degraded by core`() {
        val bridge = TypeLineBridge()
        bridge.evaluate(fontSp = 16f, lineHeightMultiplier = 0.9f,
            viewportHeightPx = 480, density = 1f)
        assertEquals(Typeline2HostState.Degraded, bridge.hostState())
        assertEquals(1, bridge.stats().snapshot()["degradedCount"])
    }
}
