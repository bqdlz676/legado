package io.legado.app.core.skin.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 色彩派生层单测：通道取 / 拼回、插值端点、对比度阈值边界、越界钳回。
 * 纯 JVM，不依赖 Android / Compose 运行时。
 */
class SkinColorDeriveTest {

    private val sample: Long = 0xFF0E0C08L // 暗墨参照：alpha FF，R14 G12 B8。
    private val black: Long = ColorMix.BLACK
    private val white: Long = ColorMix.WHITE

    @Test
    fun `通道拆解 alpha red green blue`() {
        val c = ArgbColor.of(sample)
        assertEquals(255, c.alpha)
        assertEquals(14, c.red)
        assertEquals(12, c.green)
        assertEquals(8, c.blue)
    }

    @Test
    fun `通道拼回与原值一致`() {
        assertEquals(sample, ArgbColor.pack(255, 14, 12, 8))
    }

    @Test
    fun `透明档判定 不透明 半透明 全透明`() {
        assertTrue(ArgbColor.of(0xFF112233L).isOpaque)
        assertTrue(ArgbColor.of(0x80112233L).isTranslucent)
        assertTrue(ArgbColor.of(0x00112233L).isTransparent)
        assertFalse(ArgbColor.of(0x80112233L).isOpaque)
    }

    @Test
    fun `插值端点 t0 回 a t1 回 b`() {
        assertEquals(black, ColorMix.mix(black, white, 0.0))
        assertEquals(white, ColorMix.mix(black, white, 1.0))
    }

    @Test
    fun `插值中点通道为灰度`() {
        val mid = ArgbColor.of(ColorMix.mix(black, white, 0.5))
        assertEquals(128, mid.red)
        assertEquals(128, mid.green)
        assertEquals(128, mid.blue)
    }

    @Test
    fun `浅档混白 深档混黑 端点`() {
        assertEquals(white, ColorMix.lighten(black, 1.0))
        assertEquals(black, ColorMix.darken(white, 1.0))
    }

    @Test
    fun `对比度 白对黑 约 21`() {
        assertEquals(21.0, ColorContrast.contrastRatio(white, black), 0.01)
    }

    @Test
    fun `亮底取深字 暗底取浅字`() {
        assertTrue(ColorContrast.preferDarkText(white))
        assertFalse(ColorContrast.preferDarkText(black))
    }

    @Test
    fun `择优 白底取深墨 黑底取浅墨`() {
        val darkInk = 0xFF221D15L
        val lightInk = 0xFFF2E8D0L
        assertEquals(darkInk, ColorContrast.bestTextColor(white, darkInk, lightInk))
        assertEquals(lightInk, ColorContrast.bestTextColor(black, darkInk, lightInk))
    }

    @Test
    fun `降饱和 amount1 通道拉平为灰`() {
        val gray = ArgbColor.of(ColorDerive.desaturate(0xFFD9B45CL, 1.0))
        assertEquals(gray.red, gray.green)
        assertEquals(gray.green, gray.blue)
    }

    @Test
    fun `明度抬高变亮 压低变暗`() {
        val base = 0xFF808080L
        val raised = ArgbColor.of(ColorDerive.raiseLightness(base, 0.3))
        val lowered = ArgbColor.of(ColorDerive.lowerLightness(base, 0.3))
        assertTrue(raised.red >= 128)
        assertTrue(lowered.red <= 128)
    }

    @Test
    fun `暖金偏移 端点即基准金`() {
        assertEquals(ColorDerive.WARM_GOLD, ColorDerive.warmGoldTint(sample, 1.0))
    }

    @Test
    fun `越界比例钳回 不溢出通道`() {
        assertEquals(white, ColorMix.mix(black, white, 2.0))
        assertEquals(black, ColorMix.mix(black, white, -1.0))
        val gray = ArgbColor.of(ColorDerive.desaturate(0xFFD9B45CL, 1.5))
        assertTrue(gray.red in 0..255)
        val clamped = ArgbColor.of(ColorDerive.shiftLightness(base(), 2.0))
        assertTrue(clamped.red in 0..255)
    }

    private fun base(): Long = 0xFF808080L
}
