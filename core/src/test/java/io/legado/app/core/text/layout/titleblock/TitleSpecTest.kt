package io.legado.app.core.text.layout.titleblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 题规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①charSize/lineHeight ≤0 判 invalid 回落默认；②charGap 负值钳 0 标 clamped；
 * ③maxWidthPx ≤0 判 invalid 且宽回落为调用方传入。
 */
class TitleSpecTest {

    @Test
    fun `字号非正判 invalid 并回落默认字号`() {
        // 改坏：字号 ≤0 原样保留，下行宽测算即除零 / 负宽。
        val spec = TitleSpec.of(
            charSizePx = 0f, charGapPx = 2f, maxWidthPx = 200f,
            lineHeightPx = 30f, indentPx = 0f,
        )
        assertTrue(spec.invalid)
        assertEquals(TitleSpec.DEFAULT_CHAR_SIZE_PX, spec.charSizePx, 0.001f)
    }

    @Test
    fun `行高非正判 invalid 并回落默认行高`() {
        val spec = TitleSpec.of(
            charSizePx = 18f, charGapPx = 2f, maxWidthPx = 200f,
            lineHeightPx = -5f, indentPx = 0f,
        )
        assertTrue(spec.invalid)
        assertEquals(TitleSpec.DEFAULT_LINE_HEIGHT_PX, spec.lineHeightPx, 0.001f)
    }

    @Test
    fun `字距负值钳到 0 标 clamped 且不叠压 invalid`() {
        // 改坏：负字距原样保留，相邻字叠印。
        val spec = TitleSpec.of(
            charSizePx = 18f, charGapPx = -3f, maxWidthPx = 200f,
            lineHeightPx = 30f, indentPx = 0f,
        )
        assertTrue(spec.clamped)
        assertEquals(0f, spec.charGapPx, 0.001f)
        assertFalse(spec.invalid)
    }

    @Test
    fun `可排宽非正判 invalid 并回落调用方传入`() {
        val spec = TitleSpec.of(
            charSizePx = 18f, charGapPx = 2f, maxWidthPx = 0f,
            lineHeightPx = 30f, indentPx = 0f,
        )
        assertTrue(spec.invalid)
        assertEquals(TitleSpec.DEFERRED_WIDTH_PX, spec.maxWidthPx, 0.001f)
    }

    @Test
    fun `缩进负值钳 0`() {
        val spec = TitleSpec.of(
            charSizePx = 18f, charGapPx = 2f, maxWidthPx = 200f,
            lineHeightPx = 30f, indentPx = -8f,
        )
        assertEquals(0f, spec.indentPx, 0.001f)
    }
}
