package io.legado.app.core.a2.tabled2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tabled2 三件（TableKernel2 / PipeRow2 / Table2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：管道行 / 对齐行解析；列不足补空、列超出截断；
 * 转义竖线还原；空单元格判定；空行 / 非管道行边界收口；对齐族四值分桶。
 */
class Tabled2Test {

    /** 正例：两列表头 + 左右对齐 + 一行数据，列数一致，PLAIN。 */
    @Test
    fun plainTwoColHeaderAlignRows() {
        val lines = listOf("| a | b |", "|:--|--:|", "| 1 | 2 |")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(2, block.colCount)
        assertEquals("a", block.header.cells[0].text)
        assertEquals("b", block.header.cells[1].text)
        assertEquals(CellAlign2.LEFT, block.align.aligns[0])
        assertEquals(CellAlign2.RIGHT, block.align.aligns[1])
        assertEquals(1, block.rows.size)
        assertEquals("1", block.rows[0].cells[0].text)
        assertEquals("2", block.rows[0].cells[1].text)
        assertEquals(Table2Mark2.PLAIN, block.mark)
    }

    /** 正例：中对齐 `:-:` 识别为 CENTER。 */
    @Test
    fun alignCenterDetected() {
        val lines = listOf("| x |", "|:-:|", "| y |")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(CellAlign2.CENTER, block.align.aligns[0])
        assertEquals(1, block.rows.size)
    }

    /** 正例：三列两行数据，行列各 3 单元格，空单元格 0。 */
    @Test
    fun plainThreeColsTwoRows() {
        val lines = listOf(
            "|h1|h2|h3|",
            "|---|---|---|",
            "|a|b|c|",
            "|d|e|f|",
        )
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(3, block.colCount)
        assertEquals(2, block.rows.size)
        assertEquals(3, block.rows[0].cells.size)
        assertEquals(3, block.rows[1].cells.size)
        assertEquals(0, block.emptyCells)
        assertEquals(Table2Mark2.PLAIN, block.mark)
    }

    /** 边界：数据行只有 1 列，补空到 2 列，补位行 1，标 ASSUMED。 */
    @Test
    fun shortRowPaddedAssumed() {
        val lines = listOf("| h1 | h2 |", "|----|----|", "| only |")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(1, block.paddedRows)
        assertEquals(0, block.clampedRows)
        assertEquals(2, block.rows[0].cells.size)
        assertTrue(block.rows[0].cells[1].empty)
        assertEquals(Table2Mark2.ASSUMED, block.mark)
    }

    /** 边界：数据行 3 列超出表头 2 列，截断多余列，标 CLAMPED。 */
    @Test
    fun longRowClamped() {
        val lines = listOf("| h1 | h2 |", "|----|----|", "| a | b | c |")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(0, block.paddedRows)
        assertEquals(1, block.clampedRows)
        assertEquals(2, block.rows[0].cells.size)
        assertEquals("a", block.rows[0].cells[0].text)
        assertEquals("b", block.rows[0].cells[1].text)
        assertEquals(Table2Mark2.CLAMPED, block.mark)
    }

    /** 正例：转义竖线 `\|` 还原为字面竖线，转义标记落位。 */
    @Test
    fun escapedPipeInCell() {
        val lines = listOf("| a\\|b | c |", "|------|---|")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(2, block.colCount)
        assertEquals("a|b", block.header.cells[0].text)
        assertTrue(block.header.cells[0].escaped)
        assertEquals("c", block.header.cells[1].text)
        assertFalse(block.header.cells[1].escaped)
    }

    /** 正例：相邻双竖线空单元格判定，表头与数据行各计一个空单元格。 */
    @Test
    fun emptyCellDetected() {
        val lines = listOf("| a || b |", "|---|---|", "| | x |")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertTrue(block.header.cells[1].empty)
        assertTrue(block.rows[0].cells[0].empty)
        assertEquals(2, block.emptyCells)
    }

    /** 边界：单元格首尾空白裁剪，原始片段保留供回源。 */
    @Test
    fun trimCellSpaces() {
        val lines = listOf("|  a  |  b  |", "|-----|-----|")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals("a", block.header.cells[0].text)
        assertEquals("b", block.header.cells[1].text)
        assertTrue(block.header.cells[0].raw.contains("a"))
    }

    /** 正例：四种对齐族 `:--` / `:-:` / `--:` / `--` 逐列落位。 */
    @Test
    fun alignRowFourVariants() {
        val lines = listOf(
            "| l | c | r | n |",
            "|:--|:-:|--:|---|",
        )
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(CellAlign2.LEFT, block.align.aligns[0])
        assertEquals(CellAlign2.CENTER, block.align.aligns[1])
        assertEquals(CellAlign2.RIGHT, block.align.aligns[2])
        assertEquals(CellAlign2.NONE, block.align.aligns[3])
    }

    /** 边界：空行与块外段落触发边界收口，扫描只入账一个块。 */
    @Test
    fun boundaryStopsAtBlankAndParagraph() {
        val lines = listOf(
            "| a | b |",
            "|---|---|",
            "| 1 | 2 |",
            "",
            "尾部段落文字",
        )
        val scan = TableKernel2.scan(lines)
        assertEquals(1, scan.blocks.size)
        assertEquals(1, scan.blocks[0].rows.size)
        assertEquals(2, scan.nonTableLines)
    }

    /** 正例：两个被空行隔开的表格块分别入账。 */
    @Test
    fun scanTwoBlocks() {
        val lines = listOf(
            "| a |",
            "|---|",
            "| 1 |",
            "",
            "| x |",
            "|---|",
            "| 9 |",
        )
        val scan = TableKernel2.scan(lines)
        assertEquals(2, scan.blocks.size)
        assertEquals("a", scan.blocks[0].header.cells[0].text)
        assertEquals("x", scan.blocks[1].header.cells[0].text)
        assertEquals(1, scan.nonTableLines)
    }

    /** 非法：管道行后次行非对齐行，不构成表格块，两行均计非表格。 */
    @Test
    fun missingAlignRowNotTable() {
        val lines = listOf("| a | b |", "普通段落文字")
        val scan = TableKernel2.scan(lines)
        assertEquals(0, scan.blocks.size)
        assertEquals(2, scan.nonTableLines)
    }

    /** 非法：整行裸竖线拆不出列，返回 INVALID 占位回执。 */
    @Test
    fun headerNoColumnInvalid() {
        val block = TableKernel2.parseBlock(listOf("|"), 0)!!
        assertEquals(0, block.colCount)
        assertEquals(Table2Mark2.INVALID, block.mark)
        assertTrue(block.issues.contains("header-no-column"))
    }

    /** 边界：对齐行列数多于表头，多余对齐列丢弃，标 CLAMPED。 */
    @Test
    fun alignLongClamped() {
        val lines = listOf("| h1 | h2 |", "|---|---|---|")
        val block = TableKernel2.parseBlock(lines, 0)!!
        assertEquals(2, block.align.aligns.size)
        assertEquals(Table2Mark2.CLAMPED, block.mark)
        assertTrue(block.issues.contains("align-long"))
    }

    /** 计数：累加器对账轮次 / 块数 / 行数 / 单元格数 / 非法分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val plain = TableKernel2.parseBlock(
            listOf("|h1|h2|h3|", "|---|---|---|", "|a|b|c|", "|d|e|f|"),
            0,
        )!!
        val invalid = TableKernel2.parseBlock(listOf("|"), 0)!!
        val recorder = Table2Stats2Recorder()
        recorder.record(plain)
        recorder.record(invalid)
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(2, snap.blockCount)
        assertEquals(3, snap.rowCount)
        assertEquals(9, snap.cellCount)
        assertEquals(0, snap.paddedRowCount)
        assertEquals(0, snap.clampedRowCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Table2Stats2.Empty.rounds)
        assertEquals(0, Table2Stats2.Empty.invalidCount)
    }
}
