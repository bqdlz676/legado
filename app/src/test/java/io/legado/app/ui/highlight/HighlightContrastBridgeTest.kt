package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 桥接断言：经 [HighlightContrastBridge] 回读 core SkincontrastHost 的亮度与对比比。
 * 期望值按 WCAG 2.1 公式手算：线性化 → 0.2126 / 0.7152 / 0.0722 加权 →（亮者 +0.05）/（暗者 +0.05）。
 */
class HighlightContrastBridgeTest {

    private val bridge = HighlightContrastBridge()

    private fun color(r: Int, g: Int, b: Int) = HighlightColor(255, r, g, b)

    @Test
    fun `black on white reaches maximum ratio twenty one`() {
        val entry = bridge.evaluate(color(0, 0, 0), color(255, 255, 255), 4.5f)
        assertEquals(21.0f, entry.ratio, 1e-3f)
        assertEquals(0f, entry.fgLuminance, 1e-3f)
        assertEquals(1f, entry.bgLuminance, 1e-3f)
    }

    @Test
    fun `white on black reaches maximum ratio twenty one`() {
        val entry = bridge.evaluate(color(255, 255, 255), color(0, 0, 0), 4.5f)
        assertEquals(21.0f, entry.ratio, 1e-3f)
        assertEquals(1f, entry.fgLuminance, 1e-3f)
        assertEquals(0f, entry.bgLuminance, 1e-3f)
    }

    @Test
    fun `red on black luminance and ratio hand computed`() {
        // 红通道 255 线性化为 1，绿 / 蓝为 0；L = 0.2126·1 = 0.2126。
        // 对比比 = (0.2126 + 0.05) / (0 + 0.05) = 0.2626 / 0.05 = 5.252。
        val entry = bridge.evaluate(color(255, 0, 0), color(0, 0, 0), 4.5f)
        assertEquals(0.2126f, entry.fgLuminance, 1e-3f)
        assertEquals(5.252f, entry.ratio, 1e-3f)
    }

    @Test
    fun `identical colors drop ratio to one`() {
        val entry = bridge.evaluate(color(119, 119, 119), color(119, 119, 119), 2f)
        assertEquals(1.0f, entry.ratio, 1e-3f)
    }

    @Test
    fun `white on black passes threshold with no suggestion`() {
        val entry = bridge.evaluate(color(255, 255, 255), color(0, 0, 0), 4.5f)
        assertEquals(true, entry.passes)
    }
}
