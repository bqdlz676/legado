package io.legado.app.core.text.layout.piece

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 散篇判定单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①未知 kind 归 OTHER 标 assumed；②lineCount ≤0 判 invalid 跳过；
 * ③title 空标 untitled 仍起排。每条用例标注「改坏哪条生产规则会让它红」。
 */
class PieceTest {

    @Test
    fun `未知种类归 OTHER 并标 assumed`() {
        // 改坏：未知名漏回落 OTHER，或回落了不标 assumed / invalid，即红。
        val unknown = Piece.of(pieceId = "p1", kindName = "mystery", lineCount = 5, hasSignature = false, title = "某篇")
        assertEquals(PieceKind.OTHER, unknown.kind)
        assertTrue(unknown.invalid)
        assertTrue(unknown.assumed)
        assertFalse(unknown.untitled)
    }

    @Test
    fun `行数非正判 invalid 跳过起排判定`() {
        // 改坏：0 / 负行数漏标 invalid，即红。
        val zero = Piece.of(pieceId = "p2", kindName = "preface", lineCount = 0, hasSignature = false, title = "空篇")
        assertTrue(zero.invalid)

        val negative = Piece.of(pieceId = "p3", kindName = "preface", lineCount = -3, hasSignature = false, title = "负篇")
        assertTrue(negative.invalid)
    }

    @Test
    fun `题空标 untitled 但仍是有效篇仍起排`() {
        // 改坏：把无题误判成 invalid，或漏标 untitled，即红。
        val blank = Piece.of(pieceId = "p4", kindName = "letter", lineCount = 3, hasSignature = false, title = "   ")
        assertTrue(blank.untitled)
        assertFalse(blank.invalid)
        assertFalse(blank.assumed)

        val empty = Piece.of(pieceId = "p5", kindName = "letter", lineCount = 3, hasSignature = false, title = "")
        assertTrue(empty.untitled)
        assertFalse(empty.invalid)
    }
}
