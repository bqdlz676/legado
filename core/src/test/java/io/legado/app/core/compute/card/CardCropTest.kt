package io.legado.app.core.compute.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardCrop] 预设尺寸与段落裁切单测：三档像素尺寸、超长保留前 N 段补省略号、未超限原样、
 * 空表与非正宽兜底逐条钉死；纯 JVM，只用 org.junit，不碰文件系统与密度。
 */
class CardCropTest {

    @Test
    fun `three presets compute integer pixel dimensions from base width`() {
        // 红点：任一档宽高比算错，本断言红。
        assertEquals(300 to 300, CardCrop.sizeOf(CardPreset.Square1x1, 300))
        assertEquals(300 to 400, CardCrop.sizeOf(CardPreset.Portrait3x4, 300))
        assertEquals(300 to 600, CardCrop.sizeOf(CardPreset.Long1x2, 300))
    }

    @Test
    fun `over limit keeps first n paragraphs and marks last with ellipsis`() {
        // 红点：超限时未保留前 N 段，或末段未补省略号，本断言红。
        val paragraphs = listOf("第一段", "第二段", "第三段", "第四段", "第五段")
        val result = CardCrop.clampParagraphs(paragraphs, maxParagraphs = 3)
        assertTrue(result.clamped)
        assertEquals(3, result.paragraphs.size)
        assertEquals("第一段", result.paragraphs[0])
        assertEquals("第二段", result.paragraphs[1])
        assertTrue(result.paragraphs[2].endsWith(CardCrop.ELLIPSIS))
    }

    @Test
    fun `within limit returns original list untouched`() {
        // 红点：未超限也被截断或追加省略号，本断言红。
        val paragraphs = listOf("甲", "乙")
        val result = CardCrop.clampParagraphs(paragraphs, maxParagraphs = 3)
        assertFalse(result.clamped)
        assertEquals(paragraphs, result.paragraphs)
    }

    @Test
    fun `empty list stays empty and non positive width floors to one`() {
        // 红点：空表被造行，或非正宽产出负 / 零尺寸，本断言红。
        assertTrue(CardCrop.clampParagraphs(emptyList(), 3).paragraphs.isEmpty())
        assertEquals(1 to 1, CardCrop.sizeOf(CardPreset.Square1x1, 0))
        assertEquals(1 to 2, CardCrop.sizeOf(CardPreset.Long1x2, -8))
    }
}
