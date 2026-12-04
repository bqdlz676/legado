package io.legado.app.core.text.layout.linemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行号反查单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑦line <1 钳首行标 clamped；⑧超总行数钳末行标 overEnd；
 * ⑨块首标 atBlockStart、图 / 注内部标 inBlock 并回退块首。
 */
class AnchorTest {

    private fun numbering(): Numbering {
        val blocks = listOf(
            Block.of(BlockKind.PARAGRAPH, lines = 1, heightPx = 0),
            Block.of(BlockKind.FIGURE, lines = 0, heightPx = 72),
            Block.of(BlockKind.PARAGRAPH, lines = 1, heightPx = 0),
        )
        return Numbering.number(blocks)
    }

    @Test
    fun `行号小于一钳到首行标clamped`() {
        val numbering = numbering()

        val zero = Anchor.anchor(numbering, 0)
        assertTrue(zero.clamped)
        assertFalse(zero.overEnd)
        assertEquals(0, zero.blockIndex)
        assertEquals(1, zero.lineInBlock)

        val negative = Anchor.anchor(numbering, -5)
        assertTrue(negative.clamped)
        assertEquals(0, negative.blockIndex)
        assertEquals(1, negative.lineInBlock)
    }

    @Test
    fun `行号超总行数钳末行标overEnd`() {
        val numbering = numbering()

        val beyond = Anchor.anchor(numbering, 6)
        assertTrue(beyond.overEnd)
        assertFalse(beyond.clamped)
        assertEquals(2, beyond.blockIndex)
        assertEquals(1, beyond.lineInBlock)
    }

    @Test
    fun `块首标atBlockStart图注内部标inBlock并落块首`() {
        val numbering = numbering()

        val paragraphStart = Anchor.anchor(numbering, 1)
        assertTrue(paragraphStart.atBlockStart)
        assertFalse(paragraphStart.inBlock)

        val figureStart = Anchor.anchor(numbering, 2)
        assertTrue(figureStart.atBlockStart)
        assertFalse(figureStart.inBlock)

        // 图内第二行不可选中：回退到块首，inBlock 留痕。
        val figureInterior = Anchor.anchor(numbering, 3)
        assertTrue(figureInterior.inBlock)
        assertEquals(1, figureInterior.lineInBlock)
        assertEquals(1, figureInterior.blockIndex)
        assertTrue(figureInterior.atBlockStart)
    }
}
