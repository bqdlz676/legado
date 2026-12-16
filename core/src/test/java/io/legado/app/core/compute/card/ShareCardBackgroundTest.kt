package io.legado.app.core.compute.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShareCardBackground] 四档背景单测：枚举封闭集、缺省回落纸白、0.05 暖金渐变常量、
 * 每档底色 / 文字 / 次阶 / 金饰配色映射逐条钉死；纯 JVM，只用 org.junit，不引 android 类型。
 */
class ShareCardBackgroundTest {

    @Test
    fun `four closed background entries are registered`() {
        // 红点：档位增删未同步本断言，或枚举值顺序漂移，本断言红。
        assertEquals(
            listOf(
                ShareCardBackground.PAPER,
                ShareCardBackground.DARK,
                ShareCardBackground.EYE_CARE,
                ShareCardBackground.XLUAN_TEXTURE,
            ),
            ShareCardBackground.values().toList(),
        )
    }

    @Test
    fun `null background falls back to paper`() {
        // 红点：旧链路 / 旧存档带 null 背景档时未回落纸白，本断言红。
        assertEquals(ShareCardBackground.PAPER, CardCommandBuilder.backgroundOrPaper(null))
        assertEquals(
            ShareCardBackground.PAPER,
            CardCommandBuilder.backgroundOrPaper(ShareCardBackground.PAPER),
        )
    }

    @Test
    fun `gold glow alpha equals spec zero point zero five`() {
        // 红点：暖金渐变 alpha 偏离规格 0.05，本断言红。
        assertEquals(0.05f, CardCommandBuilder.GOLD_GLOW_ALPHA, 1e-6f)
    }

    @Test
    fun `paper palette keeps contract four colors`() {
        val palette = CardCommandBuilder.palette(ShareCardBackground.PAPER)
        assertEquals(CardCommandBuilder.COLOR_PAPER, palette.bg)
        assertEquals(CardCommandBuilder.COLOR_INK, palette.ink)
        assertEquals(CardCommandBuilder.COLOR_MUTED, palette.muted)
        assertEquals(CardCommandBuilder.COLOR_GOLD, palette.gold)
        assertEquals(1f, palette.textureStrength, 1e-6f)
    }

    @Test
    fun `dark palette swaps to light ink and bright gold`() {
        val palette = CardCommandBuilder.palette(ShareCardBackground.DARK)
        assertNotEquals(CardCommandBuilder.COLOR_PAPER, palette.bg)
        assertEquals(CardCommandBuilder.COLOR_DARK_BG, palette.bg)
        assertEquals(CardCommandBuilder.COLOR_DARK_INK, palette.ink)
        assertEquals(CardCommandBuilder.COLOR_DARK_MUTED, palette.muted)
        assertEquals(CardCommandBuilder.COLOR_DARK_GOLD, palette.gold)
        assertNotEquals(CardCommandBuilder.COLOR_INK, palette.ink)
    }

    @Test
    fun `eye care and xuan palettes keep ink on light base`() {
        val eye = CardCommandBuilder.palette(ShareCardBackground.EYE_CARE)
        assertEquals(CardCommandBuilder.COLOR_EYE_CARE_BG, eye.bg)
        assertEquals(CardCommandBuilder.COLOR_INK, eye.ink)

        val xuan = CardCommandBuilder.palette(ShareCardBackground.XLUAN_TEXTURE)
        assertEquals(CardCommandBuilder.COLOR_XLUAN_BG, xuan.bg)
        assertEquals(CardCommandBuilder.COLOR_INK, xuan.ink)
        assertTrue(xuan.textureStrength > 1f)
        assertEquals(CardCommandBuilder.XLUAN_TEXTURE_STRENGTH, xuan.textureStrength, 1e-6f)
    }

    @Test
    fun `null palette falls back to paper palette`() {
        val palette = CardCommandBuilder.palette(null)
        assertEquals(ShareCardBackground.PAPER, palette.background)
        assertEquals(CardCommandBuilder.COLOR_PAPER, palette.bg)
    }

    @Test
    fun `resolve color maps contract colors per tier`() {
        val dark = CardCommandBuilder.palette(ShareCardBackground.DARK)
        assertEquals(
            CardCommandBuilder.COLOR_DARK_INK,
            CardCommandBuilder.resolveTextColor(CardCommandBuilder.COLOR_INK, dark),
        )
        assertEquals(
            CardCommandBuilder.COLOR_DARK_MUTED,
            CardCommandBuilder.resolveTextColor(CardCommandBuilder.COLOR_MUTED, dark),
        )
        assertEquals(
            CardCommandBuilder.COLOR_DARK_GOLD,
            CardCommandBuilder.resolveTextColor(CardCommandBuilder.COLOR_GOLD, dark),
        )
        assertEquals(
            CardCommandBuilder.COLOR_DARK_BG,
            CardCommandBuilder.resolveTextColor(CardCommandBuilder.COLOR_PAPER, dark),
        )

        val paper = CardCommandBuilder.palette(ShareCardBackground.PAPER)
        assertEquals(
            CardCommandBuilder.COLOR_MUTED,
            CardCommandBuilder.resolveTextColor(CardCommandBuilder.COLOR_MUTED, paper),
        )
        val unknown = 0xFF123456L
        assertEquals(unknown, CardCommandBuilder.resolveTextColor(unknown, paper))
    }
}
