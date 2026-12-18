package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 色阶单测。
 *
 * 颜色这种东西最容易「看着差不多就过」，所以这里全部用数值断言：
 * 断点处的取值、插值的中点、越界后的夹取、通道不被破坏。
 */
class SandboxColorRampTest {

    @Test
    fun `水面与水底分开`() {
        assertEquals(SandboxColorRamp.WATER, SandboxColorRamp.colorAt(0.0, isWater = true))
        assertEquals(SandboxColorRamp.UNDERWATER, SandboxColorRamp.colorAt(-2.0, isWater = true))
    }

    @Test
    fun `低处取绢底`() {
        assertEquals(SandboxColorRamp.LOW, SandboxColorRamp.colorAt(0.0))
    }

    @Test
    fun `中段断点取淡金`() {
        assertEquals(SandboxColorRamp.MID, SandboxColorRamp.colorAt(SandboxColorRamp.Y_MID))
    }

    @Test
    fun `高处断点取旧金`() {
        assertEquals(SandboxColorRamp.HIGH, SandboxColorRamp.colorAt(SandboxColorRamp.Y_HIGH))
    }

    @Test
    fun `顶段断点取赭褐`() {
        assertEquals(SandboxColorRamp.TOP, SandboxColorRamp.colorAt(SandboxColorRamp.Y_TOP))
    }

    @Test
    fun `超出顶段仍取赭褐`() {
        assertEquals(SandboxColorRamp.TOP, SandboxColorRamp.colorAt(999.0))
    }

    @Test
    fun `非有限高度按零处理`() {
        assertEquals(SandboxColorRamp.colorAt(0.0), SandboxColorRamp.colorAt(Double.NaN))
    }

    @Test
    fun `插值中点落在两色之间`() {
        val half = SandboxColorRamp.lerp(SandboxColorRamp.LOW, SandboxColorRamp.MID, 0.5)
        val r = SandboxColorRamp.channel(half, 16)
        assertTrue(r in (SandboxColorRamp.channel(SandboxColorRamp.MID, 16) + 1)..
            SandboxColorRamp.channel(SandboxColorRamp.LOW, 16))
    }

    @Test
    fun `插值端点精确`() {
        assertEquals(SandboxColorRamp.LOW, SandboxColorRamp.lerp(SandboxColorRamp.LOW, SandboxColorRamp.MID, 0.0))
        assertEquals(SandboxColorRamp.MID, SandboxColorRamp.lerp(SandboxColorRamp.LOW, SandboxColorRamp.MID, 1.0))
    }

    @Test
    fun `插值参数越界被夹`() {
        assertEquals(SandboxColorRamp.MID, SandboxColorRamp.lerp(SandboxColorRamp.LOW, SandboxColorRamp.MID, 9.0))
    }

    @Test
    fun `透明度不被插值破坏`() {
        val c = SandboxColorRamp.colorAt(5.0)
        assertEquals(0xFF, SandboxColorRamp.channel(c, 24))
    }

    @Test
    fun `变暗只降不升`() {
        val c = SandboxColorRamp.shade(SandboxColorRamp.LOW, 0.5)
        assertTrue(SandboxColorRamp.channel(c, 16) < SandboxColorRamp.channel(SandboxColorRamp.LOW, 16))
        assertEquals(0xFF, SandboxColorRamp.channel(c, 24))
    }

    @Test
    fun `变亮不溢出`() {
        val c = SandboxColorRamp.shade(SandboxColorRamp.TOP, 2.0)
        assertTrue(SandboxColorRamp.channel(c, 16) <= 255)
    }

    @Test
    fun `异常系数按不变处理`() {
        assertEquals(
            SandboxColorRamp.shade(SandboxColorRamp.MID, 1.0),
            SandboxColorRamp.shade(SandboxColorRamp.MID, Double.NaN),
        )
    }
}
