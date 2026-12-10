package io.legado.app.core.verticaltext

import io.legado.app.core.verticaltext.glyph.GlyphAdvance
import io.legado.app.core.verticaltext.glyph.GlyphRotate
import io.legado.app.core.verticaltext.glyph.PunctGuard
import io.legado.app.core.verticaltext.glyph.VerticalPunct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * glyph 子包规则验收：拉丁/数字/半角旋转、CJK 不旋转、前进量三档、标点映射与悬挂判定。
 */
class GlyphRotateTest {

    @Test
    fun `拉丁字母与数字需旋转`() {
        assertTrue("大写字母旋转", GlyphRotate.needsRotate('A'.code))
        assertTrue("小写字母旋转", GlyphRotate.needsRotate('z'.code))
        assertTrue("数字旋转", GlyphRotate.needsRotate('5'.code))
    }

    @Test
    fun `半角标点需旋转`() {
        assertTrue("半角逗号旋转", GlyphRotate.needsRotate(0x2C))
        assertTrue("半角句号旋转", GlyphRotate.needsRotate(0x2E))
    }

    @Test
    fun `CJK 与全角标点不旋转`() {
        assertFalse("CJK 不旋转", GlyphRotate.needsRotate('中'.code))
        assertFalse("全角逗号不旋转", GlyphRotate.needsRotate(0xFF0C))
        assertFalse("空白不旋转", GlyphRotate.needsRotate(0x20))
    }

    @Test
    fun `前进量三档`() {
        assertEquals("CJK 1.0em", 24f, GlyphAdvance.advance('中'.code, 24f), 0f)
        assertEquals("旋转字符 0.5em", 12f, GlyphAdvance.advance('A'.code, 24f), 0f)
        assertEquals("空白 0f", 0f, GlyphAdvance.advance(0x20, 24f), 0f)
    }

    @Test
    fun `全角标点映射竖排等价形`() {
        assertEquals("，→、", 0x3001, VerticalPunct.map(0xFF0C))
        assertEquals("（→︵", 0xFE35, VerticalPunct.map(0xFF08))
        assertEquals("）→︶", 0xFE36, VerticalPunct.map(0xFF09))
    }

    @Test
    fun `无映射字符原样返回`() {
        assertEquals("CJK 原样返回", '中'.code, VerticalPunct.map('中'.code))
    }

    @Test
    fun `悬挂标点判定`() {
        assertTrue("。可悬挂", PunctGuard.isHanging(0x3002))
        assertTrue("、可悬挂", PunctGuard.isHanging(0x3001))
        assertTrue("，可悬挂", PunctGuard.isHanging(0xFF0C))
        assertTrue("」可悬挂", PunctGuard.isHanging(0x300D))
        assertTrue("）可悬挂", PunctGuard.isHanging(0xFF09))
        assertFalse("CJK 不可悬挂", PunctGuard.isHanging('中'.code))
    }
}
