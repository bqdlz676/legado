package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MarginNoteLayout] 页边批注版式与引线单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：右栏优先、右不足转左、两侧不足转脚注、垂直避让、同行错开、引线三点、截断省略、
 * 竖排下方、空批注 / 宽 0 / 越界 / 负间距拒绝、超上限压缩、确定性；每条标注改坏哪条会红。
 */
class MarginNoteLayoutTest {

    private fun note(id: String, line: Int, x: Float = 2f, text: String = "批注内容") =
        MarginNoteInput(noteId = id, anchorLine = line, anchorX = x, text = text)

    private fun spec(
        bodyLines: Int = 10,
        bodyWidth: Float = 40f,
        bodyHeight: Float = 30f,
        right: Float = 12f,
        left: Float = 12f,
        bottom: Float = 8f,
        lineHeight: Float = 1.2f,
        charCell: Float = 1f,
        gap: Float = 0.6f,
        maxNotes: Int = 8,
        vertical: Boolean = false,
    ) = MarginNoteSpec(
        bodyLineCount = bodyLines, bodyWidthCells = bodyWidth, bodyHeightCells = bodyHeight,
        rightMarginWidth = right, leftMarginWidth = left, bottomBandHeight = bottom,
        lineHeightCells = lineHeight, charCellWidth = charCell, verticalGapCells = gap,
        maxNotes = maxNotes, vertical = vertical,
    )

    @Test
    fun `单条批注优先落右栏`() {
        // 红点：右栏有宽却排到左栏 / 地脚带，或未落 Placed。
        val result = MarginNoteLayout.plan(listOf(note("n1", 0)), spec())
        assertTrue(result is MarginNoteResult.Placed)
        val placed = result as MarginNoteResult.Placed
        assertEquals(1, placed.notes.size)
        assertEquals(MarginColumn.RIGHT, placed.notes.single().column)
        assertTrue(placed.notes.single().box.xCells > 40f)
    }

    @Test
    fun `右栏不足转左栏`() {
        // 红点：右栏折不出有效宽时未转左栏，或左栏框 x 未落到版心左侧。
        val result = MarginNoteLayout.plan(
            listOf(note("n1", 2, text = "一段需要左栏承接的批注")), spec(right = 0.5f),
        )
        val placed = result as MarginNoteResult.Placed
        assertEquals(MarginColumn.LEFT, placed.notes.single().column)
        assertTrue(placed.notes.single().box.xCells < 0f)
    }

    @Test
    fun `两侧页边不足转页末脚注`() {
        // 红点：两侧都放不下时未转 Footnoted，或脚注清单为空 / 原文被丢。
        val result = MarginNoteLayout.plan(
            listOf(note("n1", 3, text = "两侧页边都接不住的长批注内容")), spec(right = 0.5f, left = 0.5f),
        )
        assertTrue(result is MarginNoteResult.Footnoted)
        val footnoted = result as MarginNoteResult.Footnoted
        assertEquals(1, footnoted.notes.size)
        assertEquals("n1", footnoted.notes.single().noteId)
        assertTrue(footnoted.reason.isNotEmpty())
    }

    @Test
    fun `相邻批注按垂直间距避让`() {
        // 红点：第二条框压进第一条框（含间距）。
        val notes = listOf(note("n1", 0), note("n2", 1))
        val placed = MarginNoteLayout.plan(notes, spec(gap = 0.6f)) as MarginNoteResult.Placed
        val first = placed.notes[0]
        val second = placed.notes[1]
        val minBottom = first.box.yCells + first.box.heightCells + 0.6f
        assertTrue(second.box.yCells >= minBottom - 1e-6f)
    }

    @Test
    fun `同一锚行多条水平错开`() {
        // 红点：同行第二条框与第一条框 x 重合（未错开）。
        val notes = listOf(note("n1", 0), note("n2", 0))
        val placed = MarginNoteLayout.plan(notes, spec()) as MarginNoteResult.Placed
        assertEquals(2, placed.notes.size)
        assertTrue(placed.notes[1].box.xCells > placed.notes[0].box.xCells)
        assertTrue(placed.notes[1].box.widthCells <= placed.notes[0].box.widthCells)
    }

    @Test
    fun `引线三点连通锚点与批注框边`() {
        // 红点：起点未贴版心边、终点未贴框边、肘点 y 未对齐锚行。
        val placed = MarginNoteLayout.plan(listOf(note("n1", 1, x = 3f)), spec()) as MarginNoteResult.Placed
        val note = placed.notes.single()
        val guide = note.guide
        assertEquals(40f, guide.start.x, 1e-6f)
        assertEquals(note.box.xCells, guide.end.x, 1e-6f)
        assertEquals(guide.start.y, guide.elbow.y, 1e-6f)
        assertTrue(guide.elbow.x > guide.start.x)
        assertTrue(guide.elbow.x < guide.end.x)
    }

    @Test
    fun `过长批注按可容行数截断并标省略`() {
        // 红点：超容量批注未标截断 / 省略，或占用行数超出可容行数。
        val longText = "字".repeat(100)
        val placed = MarginNoteLayout.plan(
            listOf(note("n1", 0, text = longText)), spec(bodyHeight = 4f, right = 3f),
        ) as MarginNoteResult.Placed
        val note = placed.notes.single()
        assertTrue(note.truncated)
        assertTrue(note.ellipsis)
        assertEquals(3, note.charsPerLine)
        assertEquals(3, note.linesEstimate)
    }

    @Test
    fun `竖排模式批注转下方地脚带`() {
        // 红点：竖排下批注仍落左右栏，或框 / 引线未落到版心下方。
        val placed = MarginNoteLayout.plan(
            listOf(note("n1", 2, x = 5f, text = "竖排下方批注")), spec(vertical = true),
        ) as MarginNoteResult.Placed
        val note = placed.notes.single()
        assertEquals(MarginColumn.BOTTOM, note.column)
        assertTrue(note.box.yCells >= 30f)
        assertEquals(30f, note.guide.start.y, 1e-6f)
    }

    @Test
    fun `批注为空落数据不足`() {
        // 红点：空批注列表被静默排成空 Placed。
        val result = MarginNoteLayout.plan(emptyList(), spec())
        assertTrue(result is MarginNoteResult.InsufficientData)
        assertTrue((result as MarginNoteResult.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `页边宽为零拒绝落数据不足`() {
        // 红点：左右页边宽均 0 时仍尝试排框。
        val result = MarginNoteLayout.plan(listOf(note("n1", 0)), spec(right = 0f, left = 0f))
        assertTrue(result is MarginNoteResult.InsufficientData)
    }

    @Test
    fun `锚定行越界落数据不足`() {
        // 红点：锚行 ≥ 正文行数时未判越界。
        val result = MarginNoteLayout.plan(listOf(note("n1", 10)), spec(bodyLines = 10))
        assertTrue(result is MarginNoteResult.InsufficientData)
        assertTrue((result as MarginNoteResult.InsufficientData).reason.contains("越界"))
    }

    @Test
    fun `批注条数超上限压缩落Stacked`() {
        // 红点：超上限未落 Stacked，或压缩清单条数不等于超出部分。
        val notes = (1..5).map { note("n$it", it - 1) }
        val result = MarginNoteLayout.plan(notes, spec(maxNotes = 3))
        assertTrue(result is MarginNoteResult.Stacked)
        val stacked = result as MarginNoteResult.Stacked
        assertEquals(3, stacked.notes.size)
        assertEquals(2, stacked.compressed.size)
        assertTrue(stacked.reason.isNotEmpty())
    }

    @Test
    fun `同规格两次落位结果确定`() {
        // 红点：同一份输入两次排框坐标 / 引线不一致（非确定性）。
        val notes = listOf(note("n1", 1), note("n2", 3), note("n3", 1))
        val a = MarginNoteLayout.plan(notes, spec()) as MarginNoteResult.Placed
        val b = MarginNoteLayout.plan(notes, spec()) as MarginNoteResult.Placed
        assertEquals(a.notes.size, b.notes.size)
        a.notes.zip(b.notes).forEach { (x, y) ->
            assertEquals(x.box.xCells, y.box.xCells, 1e-6f)
            assertEquals(x.box.yCells, y.box.yCells, 1e-6f)
            assertEquals(x.guide.end.x, y.guide.end.x, 1e-6f)
        }
    }

    @Test
    fun `垂直间距为负拒绝落数据不足`() {
        // 红点：负避让间距被按 0 静默兜底。
        val result = MarginNoteLayout.plan(listOf(note("n1", 0)), spec(gap = -1f))
        assertTrue(result is MarginNoteResult.InsufficientData)
        assertTrue((result as MarginNoteResult.InsufficientData).reason.contains("间距为负"))
    }

    @Test
    fun `脚注条目保留原文与锚定行`() {
        // 红点：转脚注后原文被截断 / 改写，或锚行丢失。
        val result = MarginNoteLayout.plan(
            listOf(note("n1", 4, text = "完整保留的脚注原文")), spec(right = 0.5f, left = 0.5f),
        )
        val entry = (result as MarginNoteResult.Footnoted).notes.single()
        assertEquals("完整保留的脚注原文", entry.text)
        assertEquals(4, entry.anchorLine)
    }
}
