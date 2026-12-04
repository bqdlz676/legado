package io.legado.app.core.text.layout.linemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排版块折算口径单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①行数缺失按高度折算、折算失败按 1 行标 assumed；②负高度钳 0；③各类块 lineCost 口径。
 */
class BlockTest {

    @Test
    fun `行数缺失按高度折算折算不出按一行兜底标assumed`() {
        // 48px / 24px 行高 = 2 行，折算成功：converted 留痕，不标 assumed。
        val byHeight = Block.of(BlockKind.PARAGRAPH, lines = 0, heightPx = 48)
        assertEquals(2, byHeight.lineCost)
        assertTrue(byHeight.converted)
        assertFalse(byHeight.assumed)
        assertFalse(byHeight.invalid)

        // 高度 0 折算不出：按 1 行兜底，invalid 与 assumed 同时留痕。
        val fallback = Block.of(BlockKind.PARAGRAPH, lines = -3, heightPx = 0)
        assertEquals(1, fallback.lineCost)
        assertTrue(fallback.assumed)
        assertTrue(fallback.invalid)
        assertFalse(fallback.converted)

        // 行高非法（≤0）同样折算不出。
        val badLineHeight = Block.of(BlockKind.NOTE, lines = 0, heightPx = 24, lineHeightPx = 0)
        assertEquals(1, badLineHeight.lineCost)
        assertTrue(badLineHeight.assumed)
        assertTrue(badLineHeight.invalid)
    }

    @Test
    fun `负高度钳零并标invalid`() {
        val figure = Block.of(BlockKind.FIGURE, lines = 0, heightPx = -10)
        assertEquals(0, figure.heightPx)
        assertTrue(figure.invalid)
        assertTrue(figure.assumed)
        assertEquals(1, figure.lineCost)

        // 段类行数有效时负高度只标 invalid，行位仍取声明行数。
        val paragraph = Block.of(BlockKind.PARAGRAPH, lines = 4, heightPx = -5)
        assertEquals(0, paragraph.heightPx)
        assertTrue(paragraph.invalid)
        assertFalse(paragraph.assumed)
        assertEquals(4, paragraph.lineCost)
    }

    @Test
    fun `各类块lineCost口径正确空行恒一行`() {
        assertEquals(3, Block.of(BlockKind.PARAGRAPH, lines = 3, heightPx = 0).lineCost)
        assertEquals(2, Block.of(BlockKind.HEADING, lines = 2, heightPx = 0).lineCost)
        assertEquals(2, Block.of(BlockKind.FIGURE, lines = 9, heightPx = 48).lineCost)
        assertEquals(3, Block.of(BlockKind.NOTE, lines = 9, heightPx = 72).lineCost)
        // 空行占位与声明行数、高度脱钩，恒占 1 行。
        assertEquals(1, Block.of(BlockKind.BLANK, lines = 9, heightPx = 999).lineCost)
    }
}
