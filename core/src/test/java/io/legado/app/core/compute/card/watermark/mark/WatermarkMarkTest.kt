package io.legado.app.core.compute.card.watermark.mark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mark 子包单测：三类锚点占位与越界钳回、文字缩放与字号下限、不透明度档与 0..1 钳制。
 * 纯 JVM，只用 org.junit，不引 kotlin.test。
 */
class WatermarkMarkTest {

    @Test
    fun `corner anchors place box against matching canvas corner`() {
        // 红点：锚点选错角，或安全边距漏进坐标，本断言红。
        val tl = WatermarkBox.clamp(300, 400, 60, 40, WatermarkBox.Anchor.TOP_LEFT, 20)
        assertEquals(20, tl.x)
        assertEquals(20, tl.y)
        assertEquals(60, tl.width)
        assertEquals(40, tl.height)

        val tr = WatermarkBox.clamp(300, 400, 60, 40, WatermarkBox.Anchor.TOP_RIGHT, 20)
        assertEquals(220, tr.x)
        assertEquals(20, tr.y)

        val br = WatermarkBox.clamp(300, 400, 60, 40, WatermarkBox.Anchor.BOTTOM_RIGHT, 20)
        assertEquals(220, br.x)
        assertEquals(340, br.y)
    }

    @Test
    fun `oversized box shrinks to available and negative margin clamps to zero`() {
        // 红点：期望尺寸压不住可用宽高，或负边距被带进坐标，本断言红。
        val box = WatermarkBox.clamp(300, 400, 500, 500, WatermarkBox.Anchor.TOP_LEFT, 20)
        assertEquals(260, box.width)
        assertEquals(360, box.height)

        val noMargin = WatermarkBox.clamp(300, 400, 60, 40, WatermarkBox.Anchor.TOP_LEFT, -5)
        assertEquals(0, noMargin.marginPx)
        assertEquals(0, noMargin.x)
        assertEquals(0, noMargin.y)
    }

    @Test
    fun `fit keeps original size when text already fits`() {
        // 红点：短文案被无谓缩字号，本断言红。
        val fit = WatermarkFits.fit("文", fontSizePx = 20, availableWidthPx = 100, minFontSizePx = 10)
        assertEquals(20, fit.fontSizePx)
        assertEquals(20, fit.estimatedWidthPx)
        assertTrue(fit.fits)
        assertFalse(fit.floorHit)
    }

    @Test
    fun `long text scales down proportionally to available width`() {
        // 红点：缩宽未按字号 × 字数估宽，或比例算反，本断言红。
        val fit = WatermarkFits.fit("一二三四五六七八九十", 20, 100, 10)
        assertEquals(200, fit.estimatedWidthPx)
        assertEquals(10, fit.fontSizePx)
        assertEquals(0.5f, fit.scale, 1e-6f)
        assertTrue(fit.fits)
    }

    @Test
    fun `floor protects minimum font size and flags floor hit`() {
        // 红点：字号被压到下限以下，或触下限未留痕，本断言红。
        val fit = WatermarkFits.fit("一二三四五六七八九十十一十二十三十四十五十六十七十八十九二十", 20, 60, 12)
        assertEquals(12, fit.fontSizePx)
        assertTrue(fit.floorHit)
        assertFalse(fit.fits)
    }

    @Test
    fun `empty text measures zero width and stays original size`() {
        val fit = WatermarkFits.fit("", 20, 100, 10)
        assertEquals(0, fit.estimatedWidthPx)
        assertEquals(20, fit.fontSizePx)
        assertTrue(fit.fits)
    }

    @Test
    fun `opacity returns fixed tier value and clamps to zero one`() {
        // 红点：明暗档取值互换，或越界值未钳 0..1，本断言红。
        assertEquals(WatermarkOpacity.LIGHT_OPACITY, WatermarkOpacity.opacity(ToneTier.LIGHT), 1e-6f)
        assertEquals(WatermarkOpacity.DARK_OPACITY, WatermarkOpacity.opacity(ToneTier.DARK), 1e-6f)
        assertEquals(0f, WatermarkOpacity.clamp(-0.5f), 1e-6f)
        assertEquals(1f, WatermarkOpacity.clamp(1.4f), 1e-6f)
    }

    @Test
    fun `watermark kind declares exactly three marks`() {
        assertEquals(3, WatermarkKind.values().size)
    }
}
