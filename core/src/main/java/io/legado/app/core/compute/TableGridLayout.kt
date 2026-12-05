package io.legado.app.core.compute

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 正文中简易表格的排版网格纯 JVM 内核（零 Android / ui 依赖，不持平台 `Paint`、不读皮肤谱系）。
 *
 * 为什么归 core：给定行列表格文本、版心宽、字号后，列宽按各列最大内容宽分配、总宽超版心时
 * 按比例压缩并允许列内换行、行高取列内最大行数、空单元格补位不塌陷、上一行留空按纵向合并、
 * 压不下的列允许横向溢出并挂截断标记，都是规则化的几何与文本流决策；本件只出「网格 + 列宽 +
 * 折行 + 合并 / 表头 / 截断标记」决策数据，不绘边框、不接翻页手势、不出像素坐标。
 *
 * 〔与 W55 横排分页 [HorizontalPaginationBudget] 的分工〕W55 负责整章图文混排切多页（页、块、
 * 跨页切点、插图绕排、寡行孤行、标点挤压省格池）；本件只排单张表格网格，**不管分页**——表格
 * 落在第几页、跨页如何拆条带，归 W55 分页预算与上层装配。本件不产页序、不产跨页切点。
 * 〔与 W88 节奏 [TypographicRhythm] 的分工〕W88 负责字号 / 行距 / 字距 / 段间距四值度量；
 * 本件**不管行距**——单元格折成几行、每行多宽由本件定，单行高、行内字距、段间留白归 W88
 * 节奏表与接线层。真实 sp→px 换算、`Paint.measureText` 字宽回填、边框 / 墨色 / 加粗绘制另单。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [LineBreakPolicy] / [HorizontalPaginationBudget] 同口径，
 * 不做 px / dp / sp 换算；西文窄体按整格估算，真实字宽归 W81 [GlyphMetricsCache] 度量端口。
 *
 * 〔边界口径〕行列表为空、折叠空白后无有效内容、列数不一致、版心宽 ≤ 0、字号 ≤ 0、行列超上限，
 * 均落 [TableGridResult.InsufficientData] 并带非空原因；禁 `null`、禁默认值兜底、禁静默降级、
 * 禁空白态。
 */
object TableGridLayout {

    // ---- 网格常量（阈值集中一处，禁散落魔法数） ----

    /** 默认行数上限：正文简易表超过此行数视为规格越界，须上层拆表或放宽上限，不在本件内截断行。 */
    const val DEFAULT_MAX_ROWS: Int = 200

    /** 默认列数上限：超过此列数表格不可读，须上层拆表；列内换行不降低列数上限。 */
    const val DEFAULT_MAX_COLUMNS: Int = 20

    /** 列宽下限（格）：压缩后低于此宽不可读，该列判横向溢出，不再往下压。 */
    const val MIN_COLUMN_CELLS: Int = 2

    /** 单元格左右内边距（格，单侧）：列宽 = 内容宽 + 两侧内边距；保证文字不贴边框。 */
    const val CELL_PADDING_CELLS: Int = 1

    /** 横向溢出截断标记：溢出列放不下的尾部行末挂此标记，提示上层还有未展示内容。 */
    const val OVERFLOW_MARKER: String = "…"

    /** 浮点比较容差（格）：自然总宽与版心宽比较时累计误差约 1e-6，留此容差避免「恰好塞下」被误判压缩。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 对一份行列表格规格出排版网格决策。
     *
     * 校验顺序固定：空序列闸 → 全空白闸 → 版心宽闸 → 字号闸 → 列数一致闸 → 行列上限闸；任一非法
     * 落 [TableGridResult.InsufficientData]，不按 0 / 默认值静默兜底。通过校验后依次算各列自然宽、
     * 纵向合并归并、自然宽可容纳直排；超版心先按比例压缩到列宽下限以上走换行档，压不下的列走
     * 横向溢出档。
     *
     * @param spec 行列表格 / 版心宽 / 字号 / 表头开关 / 行列上限规格。
     * @return [TableGridResult] 四态互斥：直排网格 / 压缩换行 / 横向溢出 / 数据不足。
     */
    fun plan(spec: TableGridSpec): TableGridResult {
        val rawRows = spec.rows

        // 空序列闸：连数据行都没有，信号整体缺失。
        if (rawRows.isEmpty()) {
            return TableGridResult.InsufficientData(
                "行列表为空：无任何数据行，须上层先解析出表格行后再排",
            )
        }
        // 全空白闸：折叠空白后无有效单元格，不排成空表占位。
        val hasAnyText = rawRows.any { row -> row.any { it.isNotBlank() } }
        if (!hasAnyText) {
            return TableGridResult.InsufficientData(
                "表格全为空白：折叠空白后无有效单元格内容，须上层补正文表格",
            )
        }
        // 版心宽闸：≤ 0 时字符无法落格，显式拒绝，不按 0 宽静默兜底。
        if (spec.contentWidthCells <= 0) {
            return TableGridResult.InsufficientData(
                "版心宽为 ${spec.contentWidthCells} 格（≤ 0），几何非法；须上层回传有效版心宽",
            )
        }
        // 字号闸：≤ 0 时字身占格无定义，显式拒绝。
        if (spec.fontSizePx <= 0f) {
            return TableGridResult.InsufficientData(
                "字号为 ${spec.fontSizePx}px（≤ 0），字身占格无定义；须上层回传有效正字号",
            )
        }

        val columnCount = rawRows.first().size
        // 首行零格闸：行列表实为空壳。
        if (columnCount == 0) {
            return TableGridResult.InsufficientData(
                "首行单元格数为 0，行列表为空；须上层回传非空行",
            )
        }
        // 列数一致闸：各行列数与首行对齐，不齐不猜缺列补空。
        rawRows.forEachIndexed { index, row ->
            if (row.size != columnCount) {
                return TableGridResult.InsufficientData(
                    "第 $index 行列数 ${row.size} 与首行列数 $columnCount 不一致；须上层对齐列数后再排",
                )
            }
        }
        // 行数上限闸：越界显式驳回，不在本件内静默截断行。
        if (rawRows.size > spec.maxRows) {
            return TableGridResult.InsufficientData(
                "行数 ${rawRows.size} 超上限 ${spec.maxRows}；须上层拆分表格或放宽行数上限",
            )
        }
        // 列数上限闸：越界显式驳回。
        if (columnCount > spec.maxColumns) {
            return TableGridResult.InsufficientData(
                "列数 $columnCount 超上限 ${spec.maxColumns}；须上层拆分表格或放宽列数上限",
            )
        }

        // 单元格归一：去首尾空白；空白格保留占位，不塌陷列位。
        val cells = rawRows.map { row -> row.map { it.trim() } }

        // 各列自然内容宽：取该列最长单元格字数；整列空白按 1 格占位。
        val naturalInner = IntArray(columnCount)
        for (c in 0 until columnCount) {
            var widest = 1
            for (r in cells.indices) widest = max(widest, cells[r][c].length)
            naturalInner[c] = widest
        }
        val pad = 2 * CELL_PADDING_CELLS
        val natural = naturalInner.map { it + pad }
        val totalNatural = natural.sum()

        // 纵向合并归并：上一行同列留空视为并入上一格（rowspan 续接）；合并续格不参与行高计算。
        val mergeUp = Array(cells.size) { BooleanArray(columnCount) }
        val rowSpan = Array(cells.size) { IntArray(columnCount) }
        for (r in cells.indices) {
            for (c in 0 until columnCount) {
                val blank = cells[r][c].isEmpty()
                // 上一格非空为合并起点；上一格本身是合并续格则沿链回溯到起点，连续留空整段并入。
                // 表头行（第 0 行）不做合并起点：首行标题格下方的留空按普通空单元格占位补位，
                // 不并入表头。
                if (r > 0 && blank && (cells[r - 1][c].isNotEmpty() || mergeUp[r - 1][c])) {
                    var top = r - 1
                    while (top > 0 && mergeUp[top][c]) top -= 1
                    if (top != 0) {
                        mergeUp[r][c] = true
                        rowSpan[top][c] += 1
                    } else {
                        rowSpan[r][c] = 1
                    }
                } else {
                    rowSpan[r][c] = 1
                }
            }
        }

        val width = spec.contentWidthCells

        // 直排档：自然总宽即可容纳，列宽取自然宽，单元格单行落位。
        if (totalNatural <= width + SQUEEZE_EPSILON) {
            val grid = buildGrid(
                cells = cells,
                widths = natural,
                naturalWidths = natural,
                mergeUp = mergeUp,
                rowSpan = rowSpan,
                header = spec.header,
                overflowed = emptyList(),
            )
            return TableGridResult.Laid(grid = grid, columns = columnCount)
        }

        // 压缩档：按「版心宽 / 自然总宽」等比收缩；收缩后低于列宽下限的列判溢出。
        val scale = width.toFloat() / totalNatural
        val overflowed = mutableListOf<Int>()
        val tentative = IntArray(columnCount)
        for (c in 0 until columnCount) {
            val squeezed = floor(natural[c] * scale).toInt()
            if (squeezed < MIN_COLUMN_CELLS) overflowed += c
            tentative[c] = max(MIN_COLUMN_CELLS, squeezed)
        }
        val allocated = tentative.sum()

        // 地板宽之和仍超版心：按列序判定落不进版心的列，补进溢出清单。
        if (allocated > width) {
            var acc = 0
            for (c in 0 until columnCount) {
                if (acc >= width) overflowed += c
                acc += MIN_COLUMN_CELLS
            }
        }

        // 换行档：无触下限列且压缩后总宽落进版心，允许列内换行，行高取列内最大行数。
        if (overflowed.isEmpty() && allocated <= width) {
            val grid = buildGrid(
                cells = cells,
                widths = tentative.toList(),
                naturalWidths = natural,
                mergeUp = mergeUp,
                rowSpan = rowSpan,
                header = spec.header,
                overflowed = emptyList(),
            )
            return TableGridResult.Wrapped(
                grid = grid,
                reason = "总宽 $totalNatural 格超版心 $width 格，按比例压缩至 $allocated 格并允许列内换行；行高取列内最大行数",
            )
        }

        // 溢出档：触下限 / 地板宽仍超版心的列保留自然宽，允许横向溢出并挂截断标记；其余列按压缩宽落位。
        val widths = natural.mapIndexed { c, n -> if (c in overflowed) n else tentative[c] }
        val grid = buildGrid(
            cells = cells,
            widths = widths,
            naturalWidths = natural,
            mergeUp = mergeUp,
            rowSpan = rowSpan,
            header = spec.header,
            overflowed = overflowed,
        )
        return TableGridResult.Overflowed(
            grid = grid,
            overflowedColumns = overflowed,
            reason = "列 ${overflowed.joinToString("、")} 无法在列宽下限 $MIN_COLUMN_CELLS 格内落进版心，允许横向溢出；溢出列非空格末行挂截断标记 $OVERFLOW_MARKER",
        )
    }

    /**
     * 把正文行按分隔符（默认制表符 `\t`）拆成行列表格；纯文本拆分，不判合法性，合法性归 [plan]。
     *
     * 为什么独立成函数：正文简易表有「行列文本」与「制表符分隔」两种上游形态，拆分与排版解耦后，
     * 换分隔符（逗号 / 竖线）只动这里，排版内核不感知来源。
     */
    fun splitDelimitedLines(lines: List<String>, delimiter: Char = '\t'): List<List<String>> =
        lines.map { it.split(delimiter) }

    // ---- 内部实现 ----

    /**
     * 汇总归一后的网格：逐格按列宽折行、挂表头 / 合并 / 截断标记；行高取本行非合并格的最大行数。
     *
     * @param overflowed 溢出列下标集合；这些列的超长尾部行末挂 [OVERFLOW_MARKER]。
     */
    private fun buildGrid(
        cells: List<List<String>>,
        widths: List<Int>,
        naturalWidths: List<Int>,
        mergeUp: Array<BooleanArray>,
        rowSpan: Array<IntArray>,
        header: Boolean,
        overflowed: List<Int>,
    ): TableGrid {
        val rows = cells.mapIndexed { r, row ->
            val tableCells = row.mapIndexed { c, text ->
                val inner = (widths[c] - 2 * CELL_PADDING_CELLS).coerceAtLeast(1)
                val merged = mergeUp[r][c]
                // 纵向合并续格不占行高：留一行空白占位供边框对齐，行数记 0 不参与行高 max。
                val lines = if (merged) {
                    listOf("")
                } else {
                    wrapCell(text, inner, truncated = overflowed.contains(c))
                }
                TableCell(
                    text = text,
                    lines = lines,
                    lineCount = if (merged) 0 else lines.size,
                    mergedUp = merged,
                    rowSpan = rowSpan[r][c],
                    header = header && r == 0,
                    truncated = !merged && overflowed.contains(c),
                )
            }
            val lineCount = tableCells.filterNot { it.mergedUp }.maxOf { it.lineCount }
            TableRow(cells = tableCells, lineCount = lineCount, header = header && r == 0)
        }
        return TableGrid(
            rows = rows,
            columnWidths = widths,
            naturalColumnWidths = naturalWidths,
            overflowMarker = OVERFLOW_MARKER,
        )
    }

    /**
     * 按列内宽把单元格文本折行；空串占位一行。溢出列超长时末行挂截断标记，不再继续折。
     *
     * 折行按整格字符切分，不做避头尾 / 词边界处理——避头尾归 `LineBreakPolicy`，本件只做定宽切块。
     */
    private fun wrapCell(text: String, innerWidth: Int, truncated: Boolean): List<String> {
        if (text.isEmpty()) return listOf("")
        val out = mutableListOf<String>()
        if (text.length <= innerWidth) {
            out += text
        } else {
            var start = 0
            while (start < text.length) {
                val end = minOf(start + innerWidth, text.length)
                out += text.substring(start, end)
                start = end
            }
        }
        // 溢出列非空格末行挂截断标记；单行格同样挂，提示该列整体溢出。
        if (truncated) {
            out[out.lastIndex] = out.last() + OVERFLOW_MARKER
        }
        return out
    }
}

/**
 * 表格单元格（不可变纯数据；折行结果与标记随本格携带，不出像素坐标）。
 *
 * @param text 归一后的单元格原文（已去首尾空白；合并续格为空串）。
 * @param lines 列内折行后的行序列；空格占位一行；合并续格为单行空白。
 * @param lineCount 本格占行数；纵向合并续格记 0，不参与行高计算。
 * @param mergedUp 本格是否向上并入上一格（上一行同列留空）。
 * @param rowSpan 纵向跨距：合并起点格记自身 + 续接格数，普通格记 1。
 * @param header 是否表头格（首行且规格开启表头标记）；加粗绘制归视觉层，本件只挂标记。
 * @param truncated 是否位于溢出列：本格所属列横向溢出版心，非空格末行挂截断标记。
 */
data class TableCell(
    val text: String,
    val lines: List<String>,
    val lineCount: Int,
    val mergedUp: Boolean,
    val rowSpan: Int,
    val header: Boolean,
    val truncated: Boolean,
)

/**
 * 表格行（不可变纯数据）。
 *
 * @param cells 本行单元格序列，顺序与列下标一致。
 * @param lineCount 行高（行数）= 本行非合并格的最大行数；空格补一行占位不塌陷。
 * @param header 是否表头行（首行且规格开启表头标记）。
 */
data class TableRow(
    val cells: List<TableCell>,
    val lineCount: Int,
    val header: Boolean,
)

/**
 * 排版后网格（不可变纯数据；决策结果整体可序列化比对，供确定性测试与上层装配消费）。
 *
 * @param rows 网格行序列，顺序即原文行序。
 * @param columnWidths 各列落位宽（格，含两侧内边距）；溢出列保留自然宽。
 * @param naturalColumnWidths 各列自然宽（未压缩前）；供上层对照压缩档位。
 * @param overflowMarker 横向溢出截断标记；未溢出网格也携带同一常量，保证结果类型稳定。
 */
data class TableGrid(
    val rows: List<TableRow>,
    val columnWidths: List<Int>,
    val naturalColumnWidths: List<Int>,
    val overflowMarker: String,
)

/**
 * 表格排版规格（不可变纯数据；判定函数只读它）。
 *
 * @param rows 行列表格；每行单元格数须一致。制表符分隔行经 [TableGridLayout.splitDelimitedLines] 拆入。
 * @param contentWidthCells 版心宽（格，一行可容字数）；非正数属非法几何。
 * @param fontSizePx 正文字号（px）；非正数属非法几何。
 * @param header 首行是否视为表头并加粗标记；加粗绘制归视觉层，本件只挂标记。
 * @param maxRows 行数上限；越界属规格越界，显式驳回。
 * @param maxColumns 列数上限；越界属规格越界，显式驳回。
 */
data class TableGridSpec(
    val rows: List<List<String>>,
    val contentWidthCells: Int,
    val fontSizePx: Float,
    val header: Boolean = true,
    val maxRows: Int = TableGridLayout.DEFAULT_MAX_ROWS,
    val maxColumns: Int = TableGridLayout.DEFAULT_MAX_COLUMNS,
)

/**
 * 表格排版封闭结果：直排网格 / 压缩换行 / 横向溢出 / 数据不足 四态互斥，禁 `null`。
 *
 * 边框绘制、墨色、加粗、对齐方式与横向滑动手势不在本件；本件只回传网格几何与折行 / 合并标记。
 */
sealed class TableGridResult {

    /**
     * 直排网格：自然总宽即可容纳版心，列宽取各列自然宽，单元格单行落位。
     *
     * @param grid 排版后网格。@param columns 列数（≥ 1）。
     */
    data class Laid(
        val grid: TableGrid,
        val columns: Int,
    ) : TableGridResult()

    /**
     * 压缩换行：自然总宽超版心，按比例压缩到列宽下限以上，列内换行容纳；行高取列内最大行数。
     *
     * @param grid 排版后网格。@param reason 压缩成因与落位宽（中文短句，可直接展示核对）。
     */
    data class Wrapped(
        val grid: TableGrid,
        val reason: String,
    ) : TableGridResult()

    /**
     * 横向溢出：部分列压缩后低于列宽下限（或地板宽之和仍超版心），保留自然宽允许横向溢出，
     * 溢出列超长尾部挂截断标记；上层须走横向滚动 / 折表分支，不得把本态解释为「已排进版心」。
     *
     * @param grid 排版后网格。@param overflowedColumns 溢出列下标（按列序）。
     * @param reason 溢出成因与涉及列（中文短句，含下限与处置方向，可直接展示核对）。
     */
    data class Overflowed(
        val grid: TableGrid,
        val overflowedColumns: List<Int>,
        val reason: String,
    ) : TableGridResult()

    /**
     * 数据不足 / 规格非法：行列表为空、全空白、列数不一致、版心宽非正、字号非正、行列超上限；
     * 上层须先补数据或对齐来源再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : TableGridResult()
}
