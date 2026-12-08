package io.legado.app.core.text.layout.piece

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落款对齐单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩无落款标 noSignature 返空几何；有落款给右对齐起始 x 与宽；
 * 超半页标 tooWide；pageW ≤0 判 invalid 返空几何。
 */
class SignatureTest {

    private fun piece(hasSignature: Boolean) =
        Piece.of(pieceId = "g", kindName = "colophon", lineCount = 4, hasSignature = hasSignature, title = "跋")

    @Test
    fun `无落款标 noSignature 返空几何`() {
        // 改坏：无落款仍出几何，或漏标 noSignature，即红。
        val result = Signature.signature(piece = piece(hasSignature = false), pageW = 300.0, signatureChars = 4, charWidthPx = 16.0)
        assertTrue(result.noSignature)
        assertEquals(false, result.present)
        assertNull(result.startX)
        assertNull(result.width)
    }

    @Test
    fun `有落款给右对齐起始 x 与所需宽`() {
        // 改坏：宽不是字数 × 字宽，或起始 x 未贴版心右沿，即红。
        val result = Signature.signature(piece = piece(hasSignature = true), pageW = 300.0, signatureChars = 4, charWidthPx = 16.0)
        val width = requireNotNull(result.width) { "落款宽应在场" }
        val startX = requireNotNull(result.startX) { "起始 x 应在场" }
        assertEquals(64.0, width, 0.0)
        assertEquals(236.0, startX, 0.0)
        assertEquals(false, result.tooWide)
        assertEquals(false, result.invalid)
    }

    @Test
    fun `落款宽超半页标 tooWide`() {
        // 改坏：超半页宽漏标 tooWide，即红。
        val result = Signature.signature(piece = piece(hasSignature = true), pageW = 300.0, signatureChars = 20, charWidthPx = 16.0)
        assertTrue(result.tooWide)
        val width = requireNotNull(result.width) { "落款宽应在场" }
        val startX = requireNotNull(result.startX) { "起始 x 应在场" }
        assertEquals(320.0, width, 0.0)
        // 宽超版心时起始 x 钳到 0，不允许负起点。
        assertEquals(0.0, startX, 0.0)
    }

    @Test
    fun `版心宽非正判 invalid 返空几何`() {
        // 改坏：pageW ≤0 漏判 invalid，即红。
        val zero = Signature.signature(piece = piece(hasSignature = true), pageW = 0.0, signatureChars = 4, charWidthPx = 16.0)
        assertTrue(zero.invalid)
        assertNull(zero.startX)
        assertNull(zero.width)

        val negative = Signature.signature(piece = piece(hasSignature = true), pageW = -8.0, signatureChars = 4, charWidthPx = 16.0)
        assertTrue(negative.invalid)
        assertNull(negative.width)
    }

    @Test
    fun `字宽非正判 invalid 返空几何`() {
        // 改坏：字宽 ≤0 仍出宽，即红。
        val result = Signature.signature(piece = piece(hasSignature = true), pageW = 300.0, signatureChars = 4, charWidthPx = 0.0)
        assertTrue(result.invalid)
        assertNull(result.startX)
    }
}
