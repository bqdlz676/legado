package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.vertical.VerticalTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D20 ① 两套排版预设单测：古籍竖排 18sp/1.8x/2.5x/无缩进，现代横排
 * 16sp/1.5x/1.0x/首行缩进 2 字；F-73 段距像素位留空。纯 JVM 断言，不触引擎。
 */
class ReaderPresetTest {

    @Test
    fun `古籍竖排预设委托竖排单源且无缩进`() {
        val preset = ReaderPresets.CLASSICAL_VERTICAL

        assertEquals(ReaderScript.ClassicalVertical, preset.script)
        assertEquals(VerticalTokens.BODY_SP, preset.fontSizeSp, 0.0f)
        assertEquals(18f, preset.fontSizeSp, 0.0f)
        assertEquals(VerticalTokens.LINE_HEIGHT_RATIO, preset.lineHeightRatio, 0.0f)
        assertEquals(1.8f, preset.lineHeightRatio, 0.0f)
        assertEquals(VerticalTokens.COLUMN_GAP_RATIO, preset.gapRatio, 0.0f)
        assertEquals(2.5f, preset.gapRatio, 0.0f)
        assertEquals(0, preset.paragraphIndentChars)
        assertFalse(preset.hasParagraphIndent)
        assertEquals(PageTurnStyle.PeelCorner, preset.turnStyle)
        assertFalse(preset.isHorizontal)
        assertFalse(preset.footerProgressLine)
    }

    @Test
    fun `现代横排预设照清单行数值首行缩进两字`() {
        val preset = ReaderPresets.MODERN_HORIZONTAL

        assertEquals(ReaderScript.ModernHorizontal, preset.script)
        assertEquals(16f, preset.fontSizeSp, 0.0f)
        assertEquals(1.5f, preset.lineHeightRatio, 0.0f)
        assertEquals(1.0f, preset.gapRatio, 0.0f)
        assertEquals(2, preset.paragraphIndentChars)
        assertTrue(preset.hasParagraphIndent)
        assertEquals(PageTurnStyle.Slide, preset.turnStyle)
        assertTrue(preset.isHorizontal)
        assertTrue(preset.footerProgressLine)
    }

    @Test
    fun `横排段距像素位 F-73 留空不拿竖排常量顶替`() {
        assertNull(ReaderPresets.MODERN_HORIZONTAL.paragraphGapDp)
    }

    @Test
    fun `按脚本方向取预设未知回落古籍竖排`() {
        assertEquals(ReaderPresets.MODERN_HORIZONTAL, ReaderPresets.byScript(ReaderScript.ModernHorizontal))
        assertEquals(ReaderPresets.CLASSICAL_VERTICAL, ReaderPresets.byScript(ReaderScript.ClassicalVertical))
    }
}
