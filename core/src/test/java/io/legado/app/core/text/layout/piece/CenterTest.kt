package io.legado.app.core.text.layout.piece

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 居中裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑦短篇无落款标 centered；⑧有落款标 signatureBlocks 不居中；
 * ⑨lineCount 超 pageLines 标 tooLong 不居中、pageLines ≤0 判 invalid。
 */
class CenterTest {

    private fun piece(lineCount: Int, hasSignature: Boolean = false) =
        Piece.of(pieceId = "c", kindName = "preface", lineCount = lineCount, hasSignature = hasSignature, title = "序")

    @Test
    fun `短篇无落款版面居中`() {
        // 改坏：三成以内无落款篇没判成 centered，即红。
        val decision = Center.center(piece = piece(3), pageLines = 30)
        assertEquals(CenterMode.CENTERED, decision.mode)
        assertFalse(decision.invalid)
    }

    @Test
    fun `有落款随落款块贴底对齐不居中`() {
        // 改坏：带落款篇仍判居中，即红——落款会被挤到版面中间，不像落款。
        val decision = Center.center(piece = piece(3, hasSignature = true), pageLines = 30)
        assertEquals(CenterMode.SIGNATURE_BLOCKS, decision.mode)
        assertFalse(decision.invalid)
    }

    @Test
    fun `篇长超一页不居中`() {
        // 改坏：超页容量篇仍判居中，即红。
        val decision = Center.center(piece = piece(31), pageLines = 30)
        assertEquals(CenterMode.TOO_LONG, decision.mode)
        assertTrue(decision.invalid)
    }

    @Test
    fun `页容量非正判 invalid`() {
        // 改坏：pageLines ≤0 漏判 invalid，即红。
        val zero = Center.center(piece = piece(3), pageLines = 0)
        assertEquals(CenterMode.TOO_LONG, zero.mode)
        assertTrue(zero.invalid)

        val negative = Center.center(piece = piece(3), pageLines = -6)
        assertTrue(negative.invalid)
    }

    @Test
    fun `中等篇幅无落款落普通左对齐块`() {
        // 改坏：超三成但未满页的篇误判居中，即红。
        val decision = Center.center(piece = piece(15), pageLines = 30)
        assertEquals(CenterMode.BLOCK, decision.mode)
        assertFalse(decision.invalid)
    }
}
