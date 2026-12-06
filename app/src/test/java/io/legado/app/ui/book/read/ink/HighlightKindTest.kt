package io.legado.app.ui.book.read.ink

import io.legado.app.help.HighlightStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D20 ⑤ 五种高亮古今统一枚举单测：分类与既有 HighlightStyle 通道对齐，
 * 批注气泡走 note 通道不加正文装饰。纯 JVM 断言，不触绘制。
 */
class HighlightKindTest {

    @Test
    fun `五种标记数量与清点常量一致`() {
        assertEquals(5, HighlightKind.entries.size)
        assertEquals(HighlightKind.KIND_COUNT, HighlightKind.entries.size)
    }

    @Test
    fun `仅批注气泡走 note 通道`() {
        assertTrue(HighlightKind.NOTE_BUBBLE.isNoteBubble)
        assertFalse(HighlightKind.PLAIN_FILL.isNoteBubble)
        assertFalse(HighlightKind.MARKER.isNoteBubble)
        assertFalse(HighlightKind.WAVY_LINE.isNoteBubble)
        assertFalse(HighlightKind.SOLID_UNDERLINE.isNoteBubble)
    }

    @Test
    fun `常规高亮装配矩形底色填充`() {
        val style = HighlightKind.PLAIN_FILL.defaultStyle(0xFFD32F2F.toInt())
        assertEquals(0xFFD32F2F.toInt(), style.fill)
        assertEquals(HighlightStyle.FillShape.RECTANGLE, style.resolvedFillShape)
        assertNull(style.underline)
    }

    @Test
    fun `荧光笔装配马克笔填充形`() {
        val style = HighlightKind.MARKER.defaultStyle(0x80FFF176.toInt())
        assertEquals(0x80FFF176.toInt(), style.fill)
        assertEquals(HighlightStyle.FillShape.MARKER, style.resolvedFillShape)
    }

    @Test
    fun `波浪线与下划线分别装配波浪实线`() {
        val wavy = HighlightKind.WAVY_LINE.defaultStyle(0xFF1976D2.toInt())
        assertEquals(HighlightStyle.Kind.WAVY, wavy.underline?.kind)
        assertEquals(0xFF1976D2.toInt(), wavy.underline?.color)

        val solid = HighlightKind.SOLID_UNDERLINE.defaultStyle(0xFF388E3C.toInt())
        assertEquals(HighlightStyle.Kind.SOLID, solid.underline?.kind)
        assertEquals(0xFF388E3C.toInt(), solid.underline?.color)
    }

    @Test
    fun `批注气泡默认样式为空装饰`() {
        val style = HighlightKind.NOTE_BUBBLE.defaultStyle(0xFF000000.toInt())
        assertTrue(style.isEmpty)
        assertNull(style.underline)
        assertEquals(0, style.fill)
    }

    @Test
    fun `颜色为零时跟随样式内颜色不写死填充`() {
        val plain = HighlightKind.PLAIN_FILL.defaultStyle(0)
        assertEquals(0, plain.fill)
        val marker = HighlightKind.MARKER.defaultStyle(0)
        assertEquals(0, marker.fill)
    }
}
