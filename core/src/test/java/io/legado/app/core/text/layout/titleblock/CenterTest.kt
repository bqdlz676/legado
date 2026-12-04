package io.legado.app.core.text.layout.titleblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 题居中单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑦横排按行居中、竖排整块纵向居中且两者偏移不同；⑧偏移负值钳 0 标 clamped、
 * 单行题标 singleLine。
 */
class CenterTest {

    private fun spec(lineH: Float = 30f) =
        TitleSpec.of(charSizePx = 18f, charGapPx = 2f, maxWidthPx = 200f,
            lineHeightPx = lineH, indentPx = 0f)

    @Test
    fun `横排按行居中竖排整块纵向居中且两模式偏移不同`() {
        val lines = listOf("天地玄黄", "宇宙")
        val horizontal = Center.center(lines, spec(), availPx = 200f, vertical = false)
        val vertical = Center.center(lines, spec(), availPx = 200f, vertical = true)

        assertFalse(horizontal.vertical)
        assertTrue(vertical.vertical)
        assertNotEquals(horizontal.offsets, vertical.offsets)

        // 横排：每行按本行宽居中，两行余量不同偏移不同。
        assertEquals(61f, horizontal.offsets[0], 0.001f)
        assertEquals(81f, horizontal.offsets[1], 0.001f)
        // 竖排：整块高 2×30=60，整块居中，两行共用同一偏移。
        assertEquals(70f, vertical.offsets[0], 0.001f)
        assertEquals(70f, vertical.offsets[1], 0.001f)
    }

    @Test
    fun `横排偏移落负区钳 0 标 clamped`() {
        // 八字宽 158 > 可排宽 100，余量为负，钳 0 贴左沿。
        val result = Center.center(listOf("天地玄黄宇宙洪荒"), spec(), availPx = 100f,
            vertical = false)
        assertTrue(result.clamped)
        assertEquals(0f, result.offsets[0], 0.001f)
    }

    @Test
    fun `竖排整块高超纵向空间钳 0 标 clamped`() {
        val result = Center.center(listOf("一", "二", "三", "四", "五"), spec(),
            availPx = 40f, vertical = true)
        assertTrue(result.clamped)
        assertEquals(0f, result.offsets[0], 0.001f)
    }

    @Test
    fun `单行题标 singleLine`() {
        val result = Center.center(listOf("秋水"), spec(), availPx = 200f, vertical = false)
        assertTrue(result.singleLine)
        assertEquals(1, result.offsets.size)
    }

    @Test
    fun `坏规格返空偏移不抛`() {
        val badSpec = TitleSpec.of(0f, 2f, 200f, 30f, 0f)
        val result = Center.center(listOf("秋水"), badSpec, availPx = 200f, vertical = false)
        assertEquals(0, result.offsets.size)
        assertFalse(result.clamped)
    }
}
