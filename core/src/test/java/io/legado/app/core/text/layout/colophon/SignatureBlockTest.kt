package io.legado.app.core.text.layout.colophon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落款排挤版单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④字数不超上限单列竖排；⑤超上限分两列右列先；⑥两列放不下截断标 truncated；
 * ⑦空文本判 empty。夹具字身 16、行距 4、印宽 32、比例 0.5。
 */
class SignatureBlockTest {

    private val spec = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)

    @Test
    fun `字数不超上限单列竖排`() {
        // 改坏：≤8 字被拆两列，或字格列序 / 行高算错，即红。
        val result = SignatureBlock.layout("松风入耳来", spec, pageW = 400, pageH = 800)
        assertFalse(result.empty)
        assertFalse(result.truncated)
        assertEquals(1, result.columns)
        assertEquals(5, result.charCount)
        assertEquals(5, result.cells.size)
        assertTrue(result.cells.all { it.column == 0 })
        assertEquals(0, result.cells.first().x)
        assertEquals(80, result.cells.last().y)
        assertEquals(96, result.blockHeightPx)
    }

    @Test
    fun `超上限分两列右列先读`() {
        // 改坏：两列左右次序颠倒（左列先读），或右列未取前段字，即红。
        val result = SignatureBlock.layout("松风入耳来山水清音远", spec, pageW = 400, pageH = 800)
        assertFalse(result.empty)
        assertFalse(result.truncated)
        assertEquals(2, result.columns)
        assertEquals(10, result.charCount)

        val right = result.cells.filter { it.column == 0 }
        val left = result.cells.filter { it.column == 1 }
        assertEquals(5, right.size)
        assertEquals(5, left.size)
        assertEquals("松", right.first().glyph)
        assertEquals("来", right.last().glyph)
        assertEquals("山", left.first().glyph)
        assertEquals("远", left.last().glyph)
        assertTrue(right.first().x > left.first().x)
    }

    @Test
    fun `两列仍放不下只取前 N 标 truncated`() {
        // 改坏：超容量硬塞更多格，或截断不留痕 truncated，即红。
        val result = SignatureBlock.layout("松风入耳来", spec, pageW = 400, pageH = 16)
        assertTrue(result.truncated)
        assertEquals(2, result.charCount)
        assertEquals(2, result.cells.size)
        assertEquals("松", result.cells.first().glyph)
    }

    @Test
    fun `空白落款判 empty 回空格`() {
        // 改坏：空串生成幽灵空格格，或不标 empty，即红。
        val result = SignatureBlock.layout("   ", spec, pageW = 400, pageH = 800)
        assertTrue(result.empty)
        assertTrue(result.cells.isEmpty())
        assertEquals(0, result.charCount)
        assertFalse(result.truncated)
    }
}
