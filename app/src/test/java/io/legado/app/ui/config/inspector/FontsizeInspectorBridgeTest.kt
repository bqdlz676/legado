package io.legado.app.ui.config.inspector

import io.legado.app.core.host.fontsize.FontsizeMark
import io.legado.app.core.host.fontsize.FontsizeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号分级桥单测：经 [FontsizeInspectorBridge] 回读 core `fontsize` 宿主的
 * 字号快照、收口态、提示码与累计统计。每行字数手算：widthPx·10 / sizeX10（整数截断）。
 */
class FontsizeInspectorBridgeTest {

    @Test
    fun `fresh bridge starts empty at default ladder`() {
        val bridge = FontsizeInspectorBridge()
        assertEquals(FontsizeStage.Empty, bridge.stage())
        assertEquals(180, bridge.state().sizeX10)
        assertEquals(0, bridge.state().screenWidthPx)
        assertEquals(0, bridge.state().charsPerLine)
        assertEquals(3, bridge.state().ladderIndex)
        assertEquals(0, bridge.stats().eventTotal)
    }

    @Test
    fun `valid width and size become ready with chars per line`() {
        val bridge = FontsizeInspectorBridge()
        bridge.resize(1080)
        bridge.setSize(200)

        assertEquals(FontsizeStage.Ready, bridge.stage())
        assertEquals(200, bridge.state().sizeX10)
        assertEquals(54, bridge.state().charsPerLine)
        assertEquals(4, bridge.state().ladderIndex)
        // 桥确实被调：两条事件各收口一次。
        assertEquals(2, bridge.stats().eventTotal)
    }

    @Test
    fun `size above max clamps to max and degrades`() {
        val bridge = FontsizeInspectorBridge()
        bridge.resize(1080)
        bridge.setSize(400)

        assertEquals(320, bridge.state().sizeX10)
        assertEquals(1, bridge.stats().clampedCount)
        assertEquals(1, bridge.stats().invalidCount)
        assertEquals(FontsizeStage.Degraded, bridge.stage())
        assertEquals(FontsizeMark.CLAMPED, bridge.lastMark())
    }

    @Test
    fun `negative size lands failed with reason`() {
        val bridge = FontsizeInspectorBridge()
        bridge.setSize(-1)

        assertEquals(FontsizeStage.Failed, bridge.stage())
        assertEquals("size negative", bridge.reason())
        assertEquals(1, bridge.stats().rejectedCount)
    }

    @Test
    fun `narrow width degrades and falls back to default size`() {
        val bridge = FontsizeInspectorBridge()
        bridge.resize(200)

        assertEquals(FontsizeStage.Degraded, bridge.stage())
        assertEquals(180, bridge.state().sizeX10)
        assertEquals(1, bridge.stats().narrowCount)
        assertEquals(1, bridge.stats().fallbackCount)
        assertEquals(FontsizeMark.FALLBACK, bridge.lastMark())
    }

    @Test
    fun `zero width rejects and returns empty`() {
        val bridge = FontsizeInspectorBridge()
        bridge.resize(0)

        assertEquals(FontsizeStage.Empty, bridge.stage())
        assertEquals(0, bridge.state().charsPerLine)
        assertEquals(1, bridge.stats().rejectedCount)
    }

    @Test
    fun `step up and down count separately`() {
        val bridge = FontsizeInspectorBridge()
        bridge.resize(1080)
        bridge.stepUp()

        assertEquals(200, bridge.state().sizeX10)
        assertEquals(1, bridge.stats().stepUpCount)

        bridge.stepDown()
        assertEquals(180, bridge.state().sizeX10)
        assertEquals(1, bridge.stats().stepDownCount)
    }

    @Test
    fun `reset returns to empty while stats persist`() {
        val bridge = FontsizeInspectorBridge()
        bridge.resize(1080)
        bridge.setSize(200)
        bridge.reset()

        assertEquals(FontsizeStage.Empty, bridge.stage())
        assertEquals(0, bridge.state().screenWidthPx)
        assertEquals(0, bridge.state().charsPerLine)
        assertTrue(bridge.stats().eventTotal >= 1)
    }
}
