package io.legado.app.core.covercolor

import io.legado.app.core.covercolor.apply.CoverTint
import io.legado.app.core.covercolor.apply.TintBuilder
import io.legado.app.core.covercolor.apply.TintGuard
import io.legado.app.core.covercolor.apply.TintReport
import io.legado.app.core.covercolor.pick.ColorMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落地测试：覆盖空像素默认、串联出色、单色回退、亮度夹紧两端、报告行数与格式。
 */
class TintBuilderTest {

    @Test
    fun `空像素回默认灰调`() {
        val t = TintBuilder.build(intArrayOf(), 1700000000000L)
        assertEquals(0xFF808080.toInt(), t.seedColor)
        assertEquals(0xFF808080.toInt(), t.accentColor)
        assertEquals(ColorMood.NEUTRAL, t.mood)
        assertEquals(0f, t.opaqueRatio, 0.0001f)
    }

    @Test
    fun `正常像素串联出主色点缀与情绪`() {
        val pixels = intArrayOf(
            0xFFE03020.toInt(), 0xFFE03020.toInt(), 0xFFE03020.toInt(),
            0xFF2050D0.toInt(), 0xFF2050D0.toInt()
        )
        val t = TintBuilder.build(pixels, 1700000000000L)
        assertEquals(0xFF, (t.seedColor ushr 24) and 0xFF)
        assertEquals(0xFF, (t.accentColor ushr 24) and 0xFF)
        assertEquals(ColorMood.WARM, t.mood)
        assertTrue(t.opaqueRatio > 0.9f)
    }

    @Test
    fun `单色封面点缀回退主色`() {
        val pixels = intArrayOf(0xFF888888.toInt(), 0xFF888888.toInt())
        val t = TintBuilder.build(pixels, 1700000000000L)
        assertEquals(t.seedColor, t.accentColor)
        assertEquals(ColorMood.NEUTRAL, t.mood)
    }

    @Test
    fun `亮度夹紧下限与上限`() {
        val dark = TintGuard.brightnessClamp(0xFF000000.toInt())
        val darkY = 0.2126f * ((dark ushr 16) and 0xFF) / 255f +
            0.7152f * ((dark ushr 8) and 0xFF) / 255f +
            0.0722f * (dark and 0xFF) / 255f
        assertTrue(darkY >= 0.12f - 1e-4f)

        val bright = TintGuard.brightnessClamp(0xFFFFFFFF.toInt())
        val brightY = 0.2126f * ((bright ushr 16) and 0xFF) / 255f +
            0.7152f * ((bright ushr 8) and 0xFF) / 255f +
            0.0722f * (bright and 0xFF) / 255f
        assertTrue(brightY <= 0.92f + 0.02f)

        val mid = TintGuard.brightnessClamp(0xFF808080.toInt())
        assertEquals(0xFF808080.toInt(), mid)
    }

    @Test
    fun `报告三行且格式稳定可复现`() {
        val t = CoverTint(0xFFE03020.toInt(), 0xFF2050D0.toInt(), ColorMood.WARM, 0.8f)
        val lines = TintReport.describe(t)
        assertEquals(3, lines.size)
        assertEquals("主色 #E03020", lines[0])
        assertEquals("点缀 #2050D0", lines[1])
        assertEquals("情绪 WARM", lines[2])
        assertEquals(lines, TintReport.describe(t))
    }
}
