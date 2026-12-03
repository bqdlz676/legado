package io.legado.app.core.text.layout.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 色值对象与叠合单测：半透明叠层对比下降、通道可手工复算、alpha 端点退化正确。
 */
class ColorTokenTest {

    @Test
    fun `半透明叠层后对比度下降且通道可手工复算`() {
        val paper = ColorToken.opaque(247, 241, 230)
        val ink = ColorToken.opaque(26, 20, 16)
        val glow = ColorToken.opaque(212, 165, 74)

        val before = ContrastCheck.ratio(ink, paper)
        val blended = paper.blend(glow, 0.30f)
        val after = ContrastCheck.ratio(ink, blended)
        assertTrue("叠暖金辉光后对比应下降：$before -> $after", after < before)

        // 手工复算通道：等效 = 辉光·α + 底色·(1−α)，四舍五入取整
        val a = 0.30
        assertEquals(Math.round(212 * a + 247 * (1 - a)).toInt(), blended.red)
        assertEquals(Math.round(165 * a + 241 * (1 - a)).toInt(), blended.green)
        assertEquals(Math.round(74 * a + 230 * (1 - a)).toInt(), blended.blue)
    }

    @Test
    fun `alpha 端点退化为底色或叠层`() {
        val paper = ColorToken.opaque(247, 241, 230)
        val glow = ColorToken.opaque(212, 165, 74)
        assertEquals(paper.argb, paper.blend(glow, 0f).argb)
        assertEquals(glow.argb, paper.blend(glow, 1f).argb)
    }

    @Test
    fun `通道拆包与打包回环一致`() {
        val color = ColorToken.packArgb(200, 12, 34, 56)
        assertEquals(200, color.alpha)
        assertEquals(12, color.red)
        assertEquals(34, color.green)
        assertEquals(56, color.blue)
    }
}
