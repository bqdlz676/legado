package io.legado.app.core.a2.tabled2

/**
 * tabled2 纯文本表格内核：管道行 / 对齐行解析、列数不一致补位与截断、
 * 转义竖线与空单元格判定、表格块边界识别。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局；不引正则。
 * 本层只做行级静态切分，不做正文排版、不渲染版面。
 */
object TableKernel2 {

    /** 对齐列数不足时补齐的对齐族。 */
    private val DEFAULT_ALIGN = CellAlign2.NONE

    /**
     * 解析一行管道文本为行回执；单元格按出现顺序入账，列不齐补位归 [parseBlock]。
     */
    fun parseRow(line: String, index: Int): TableRow2 {
        val cells = PipeRow2.splitPipe(line).map { PipeRow2.cellOf(it) }
        return TableRow2(index = index, cells = cells, raw = line)
    }

    /**
     * 从 [start] 起解析一个表格块。
     *
     * 边界口径：
     * - [start] 行须含未转义竖线，次行须为对齐行；否则返回 null（不计入表格块）。
     * - 数据行遇到空行、不含未转义竖线的行即停；块外文本不并入块内。
     * - 列数不足：补空单元格，记 ASSUMED；列数超出：截断多余单元格，记 CLAMPED。
     * - 表头拆不出列：返回 INVALID 回执占位，不补列。
     */
    fun parseBlock(lines: List<String>, start: Int): TableBlock2? {
        if (start < 0 || start >= lines.size) return null
        val headerLine = lines[start]
        if (!PipeRow2.hasUnescapedPipe(headerLine)) return null
        val header = parseRow(headerLine, start)
        if (header.cells.isEmpty()) {
            return TableBlock2(
                header = header,
                align = TableAlign2(emptyList()),
                rows = emptyList(),
                colCount = 0,
                paddedRows = 0,
                clampedRows = 0,
                emptyCells = 0,
                mark = Table2Mark2.INVALID,
                issues = listOf("header-no-column"),
            )
        }
        if (start + 1 >= lines.size) return null
        val alignLine = lines[start + 1]
        if (!PipeRow2.isAlignRow(alignLine)) return null

        val colCount = header.cells.size
        val alignSegments = PipeRow2.splitPipe(alignLine)
        val issues = mutableListOf<String>()

        val alignAligns = alignSegments.map { PipeRow2.alignOf(it) }.toMutableList()
        var alignShort = false
        var alignLong = false
        if (alignAligns.size < colCount) {
            repeat(colCount - alignAligns.size) { alignAligns.add(DEFAULT_ALIGN) }
            alignShort = true
            issues.add("align-short")
        } else if (alignAligns.size > colCount) {
            repeat(alignAligns.size - colCount) { alignAligns.removeAt(alignAligns.size - 1) }
            alignLong = true
            issues.add("align-long")
        }

        val rows = mutableListOf<TableRow2>()
        var paddedRows = 0
        var clampedRows = 0
        var i = start + 2
        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) break
            if (!PipeRow2.hasUnescapedPipe(line)) break
            val rawRow = parseRow(line, i)
            val cells = rawRow.cells.toMutableList()
            when {
                cells.size < colCount -> {
                    repeat(colCount - cells.size) {
                        cells.add(TableCell2(text = "", raw = "", escaped = false, empty = true))
                    }
                    paddedRows++
                    issues.add("padded-row@$i")
                }
                cells.size > colCount -> {
                    repeat(cells.size - colCount) { cells.removeAt(cells.size - 1) }
                    clampedRows++
                    issues.add("clamped-row@$i")
                }
            }
            rows.add(TableRow2(index = i, cells = cells, raw = line))
            i++
        }

        val emptyCells = header.cells.count { it.empty } + rows.sumOf { it.cells.count { c -> c.empty } }
        val mark = when {
            header.cells.isEmpty() -> Table2Mark2.INVALID
            clampedRows > 0 || alignLong -> Table2Mark2.CLAMPED
            paddedRows > 0 || alignShort -> Table2Mark2.ASSUMED
            else -> Table2Mark2.PLAIN
        }
        return TableBlock2(
            header = header,
            align = TableAlign2(alignAligns),
            rows = rows,
            colCount = colCount,
            paddedRows = paddedRows,
            clampedRows = clampedRows,
            emptyCells = emptyCells,
            mark = mark,
            issues = issues,
        )
    }

    /**
     * 整份行表扫描：逐行试探表格块；未入账行计入 [TableScan2.nonTableLines]。
     */
    fun scan(lines: List<String>): TableScan2 {
        if (lines.isEmpty()) {
            return TableScan2(blocks = emptyList(), scannedLines = 0, nonTableLines = 0)
        }
        val blocks = mutableListOf<TableBlock2>()
        var nonTable = 0
        var i = 0
        while (i < lines.size) {
            val block = parseBlock(lines, i)
            if (block == null) {
                nonTable++
                i++
            } else {
                blocks.add(block)
                i += 2 + block.rows.size
            }
        }
        return TableScan2(blocks = blocks, scannedLines = lines.size, nonTableLines = nonTable)
    }
}
