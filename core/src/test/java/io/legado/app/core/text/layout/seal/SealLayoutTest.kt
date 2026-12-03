package io.legado.app.core.text.layout.seal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印文排法单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④单字居中占满；⑤两字竖排上下；⑥三字上一下二；⑦四字回文序；
 * ⑧超四字截断标 truncated；另兜空文分支。夹具印面 64、边框 8，内空 48。
 */
class SealLayoutTest {

    private val spec = SealSpec.of(sizePx = 64, borderPx = 8, style = SealStyle.ZHU_WEN)

    @Test
    fun `单字居中占满内空`() {
        // 改坏：单字落进象限格、字格边长未占满内空，即红。
        val result = SealLayout.layout("松", spec)
        assertFalse(result.empty)
        assertFalse(result.truncated)
        assertEquals(1, result.cells.size)
        assertEquals(SealSlot.CENTER, result.cells[0].slot)
        assertEquals(48, result.cellSizePx)
    }

    @Test
    fun `两字上下竖排`() {
        // 改坏：两字横排、上下次序颠倒，即红。
        val result = SealLayout.layout("松风", spec)
        assertEquals(2, result.cells.size)
        assertEquals(SealSlot.TOP, result.cells[0].slot)
        assertEquals(0, result.cells[0].row)
        assertEquals(SealSlot.BOTTOM, result.cells[1].slot)
        assertEquals(1, result.cells[1].row)
    }

    @Test
    fun `三字上一下二`() {
        // 改坏：上字落左右格、下二字次序或左右落位错，即红。
        val result = SealLayout.layout("松风耳", spec)
        assertEquals(3, result.cells.size)
        assertEquals(SealSlot.TOP, result.cells[0].slot)
        assertEquals(SealSlot.BOTTOM_LEFT, result.cells[1].slot)
        assertEquals(SealSlot.BOTTOM_RIGHT, result.cells[2].slot)
    }

    @Test
    fun `四字按右上右下左上左下回文序`() {
        // 改坏：回文序排成普通田字序（左上→右上→左下→右下），即红。
        val result = SealLayout.layout("松风入耳", spec)
        assertEquals(4, result.cells.size)
        assertEquals(SealSlot.TOP_RIGHT, result.cells[0].slot)
        assertEquals("松", result.cells[0].glyph)
        assertEquals(SealSlot.BOTTOM_RIGHT, result.cells[1].slot)
        assertEquals("风", result.cells[1].glyph)
        assertEquals(SealSlot.TOP_LEFT, result.cells[2].slot)
        assertEquals("入", result.cells[2].glyph)
        assertEquals(SealSlot.BOTTOM_LEFT, result.cells[3].slot)
        assertEquals("耳", result.cells[3].glyph)
    }

    @Test
    fun `超四字只取前四并标 truncated`() {
        // 改坏：超四字硬排五格、或截断不留痕，即红。
        val result = SealLayout.layout("松风入耳来", spec)
        assertTrue(result.truncated)
        assertEquals(4, result.cells.size)
        assertEquals("松", result.cells[0].glyph)
        assertEquals("耳", result.cells[3].glyph)
    }

    @Test
    fun `空白印文判 empty 回空格`() {
        // 改坏：空串生成幽灵空格格，或不标 empty，即红。
        val result = SealLayout.layout("   ", spec)
        assertTrue(result.empty)
        assertTrue(result.cells.isEmpty())
    }
}
