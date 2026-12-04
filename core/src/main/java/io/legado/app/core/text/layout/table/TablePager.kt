package io.legado.app.core.text.layout.table

import kotlin.math.ceil

/**
 * 分页版式规格：可用宽、行高、行间气口、单字宽；尺寸全部由调用方注入，本件不读资产、不测量字形。
 *
 * @property availableWidth 版心可用宽（px），列宽分配的总盘子。
 * @property lineHeight 单行行高（px）；折行多行按行数叠乘。
 * @property rowGap 相邻行间气口（px）；页内首行前不加气口。
 * @property charWidth 单字估宽（px）：折行数估算用；真实字宽测量归渲染接线层。
 */
data class TablePageSpec(
    val availableWidth: Int,
    val lineHeight: Int = 20,
    val rowGap: Int = 0,
    val charWidth: Int = 10,
) {
    companion object {
        /** 兜底规格：可用宽为 0 时列宽退到全下限，排版不崩；生产调用方必须注入真实宽高。 */
        val Default: TablePageSpec = TablePageSpec(availableWidth = 0)
    }
}

/**
 * 一页落位：重复表头带 + 本页行（正文 / 合计）+ 纵向占用 + 超页高标记。
 *
 * @property pageIndex 页序号，0 起。
 * @property header 本页表头行；`headerRepeat=true` 时每页重复，首页恒带。
 * @property rows 本页正文与合计行，序与落版顺序一致。
 * @property yStart 本页首行顶部 y（正文区坐标）。
 * @property yEnd 本页末行底部 y。
 * @property oversize 本页是否由超页高行独占。
 */
data class TablePage(
    val pageIndex: Int,
    val header: List<RowBox>,
    val rows: List<RowBox>,
    val yStart: Int,
    val yEnd: Int,
    val oversize: Boolean,
) {
    /** 本页行总数（不含表头带）。 */
    val rowCount: Int get() = rows.size

    /** 本页纵向占用高。 */
    val occupiedHeight: Int get() = yEnd - yStart
}

/**
 * 表格分页器：长表跨页的纯几何内核。
 *
 * 〔分页口径〕
 * 1. 表头每页重复：`headerRepeat=true` 时除首页外每页顶部仍带表头；关闭时仅首页带。
 * 2. 单行不许跨页：行放不下当前页余量即整行下推，不留半行缝；
 *    行高超页高则独占一页并标 [RowBox.oversize]，溢出部分交渲染层滚动处理，不缩行高。
 * 3. 合计行绑定末行：合计行与末条正文行同页；余量放不下时连末行一起下移，不单独成页。
 * 4. 空表直出零页；缺格补空串；非法规格（宽高 ≤0）不抛，退到下限兜底。
 */
class TablePager {

    /** 执行分页；同一输入重复调用结果一致（无随机、无状态残留）。 */
    fun paginate(
        model: TableModel,
        pageHeight: Int,
        headerRepeat: Boolean = true,
        spec: TablePageSpec = TablePageSpec.Default,
    ): TablePagerResult {
        val samples = measureSamples(model, spec.charWidth)
        val widths = ColumnWidths.compute(spec.availableWidth, model.columns, samples)

        val header = model.headerRows.mapIndexed { i, row ->
            buildRow(i, RowRole.HEADER, row, widths, spec, pageHeight)
        }
        val body = model.bodyRows.mapIndexed { i, row ->
            buildRow(i, RowRole.BODY, row, widths, spec, pageHeight)
        }
        val footer = model.footerRows.mapIndexed { i, row ->
            buildRow(i, RowRole.FOOTER, row, widths, spec, pageHeight)
        }

        val pages = mutableListOf<TablePage>()
        var i = 0
        val n = body.size
        var footerPlaced = footer.isEmpty()

        while (i < n || !footerPlaced) {
            val pageHeader = when {
                header.isEmpty() -> emptyList()
                headerRepeat || pages.isEmpty() -> header
                else -> emptyList()
            }
            val rows = mutableListOf<RowBox>()
            var used = bandHeight(pageHeader, spec.rowGap)
            var pageOversize = false

            // 超页高行独占一页：本页只放它，不并其他正文行；下一轮另起新页。
            if (i < n && body[i].oversize) {
                val row = body[i]
                rows += row
                used += row.height
                pageOversize = true
                i += 1
                pages += assemblePage(pages.size, pageHeader, rows, spec.rowGap, oversize = true)
                continue
            }

            // 普通行累加；末行与合计行绑定同页。
            while (i < n) {
                val row = body[i]
                val isLastBody = i == n - 1
                val pair = if (isLastBody && footer.isNotEmpty()) listOf(row) + footer else listOf(row)
                val pairCost = bandCost(pair, rows.isEmpty() && pageHeader.isEmpty(), spec.rowGap)

                if (used + pairCost > pageHeight) {
                    // 绑定对放不下：整对下推；新页仍放不下时降级为正文行先落、合计随行下页，
                    // 此降级只此一处，不缩行高、不拆行。
                    if (rows.isEmpty() && pair.size > 1 && used + row.height <= pageHeight) {
                        rows += row
                        used += bandCost(listOf(row), true, spec.rowGap)
                        i += 1
                        continue
                    }
                    break
                }

                rows += row
                used += bandCost(listOf(row), rows.size == 1 && pageHeader.isEmpty(), spec.rowGap)
                if (isLastBody && footer.isNotEmpty()) {
                    rows += footer
                    used += bandCost(footer, false, spec.rowGap)
                    footerPlaced = true
                }
                i += 1
            }

            // 正文已尽、合计行尚未落（空正文或绑定降级残留）：本页续放合计行。
            if (i >= n && !footerPlaced && footer.isNotEmpty()) {
                val footCost = bandCost(footer, rows.isEmpty() && pageHeader.isEmpty(), spec.rowGap)
                if (used + footCost <= pageHeight || rows.isEmpty()) {
                    rows += footer
                    used += footCost
                    footerPlaced = true
                }
            }

            if (rows.isNotEmpty() || pageHeader.isNotEmpty()) {
                pages += assemblePage(pages.size, pageHeader, rows, spec.rowGap, oversize = pageOversize)
            }
            if (i >= n && footerPlaced) break
        }

        return TablePagerResult(model, spec, widths, pages.toList())
    }

    /** 造一行落位：逐格估折行数，行高取最高格；超页高标记在此一次定死。 */
    private fun buildRow(
        ordinal: Int,
        role: RowRole,
        row: TableRow,
        widths: ColumnWidths,
        spec: TablePageSpec,
        pageHeight: Int,
    ): RowBox {
        val cells = widths.widths.mapIndexed { i, col ->
            val text = row.cells.getOrElse(i) { "" }
            val contentWidth = (col.width - 2 * ColumnWidths.CELL_PADDING).coerceAtLeast(0)
            val textWidth = text.length * spec.charWidth
            val lines = when {
                text.isEmpty() -> 1
                contentWidth <= 0 -> 1
                else -> ceil(textWidth.toDouble() / contentWidth).toInt().coerceAtLeast(1)
            }
            CellBox(
                columnOrdinal = i,
                text = text,
                x = col.x,
                width = col.width,
                wrapped = lines > 1,
                lines = lines,
            )
        }
        val maxLines = cells.maxOf { it.lines }.coerceAtLeast(1)
        val height = spec.lineHeight * maxLines
        return RowBox(
            ordinal = ordinal,
            role = role,
            y = 0,
            height = height,
            cells = cells,
            oversize = height > pageHeight,
        )
    }

    /** 逐列取最长样本宽（字数 × 单字估宽），供列宽件判超宽。 */
    private fun measureSamples(model: TableModel, charWidth: Int): List<Int> {
        val samples = IntArray(model.columnCount)
        fun scan(row: TableRow) {
            row.cells.forEachIndexed { i, text ->
                if (i < samples.size) {
                    val w = text.length * charWidth
                    if (w > samples[i]) samples[i] = w
                }
            }
        }
        model.headerRows.forEach(::scan)
        model.bodyRows.forEach(::scan)
        model.footerRows.forEach(::scan)
        return samples.toList()
    }

    /** 一带行总高：首行前不加气口，相邻行加 rowGap。 */
    private fun bandHeight(rows: List<RowBox>, rowGap: Int): Int {
        if (rows.isEmpty()) return 0
        return rows.sumOf { it.height } + rowGap * (rows.size - 1)
    }

    /** 一带行增量成本：[firstInBand] 决定是否为首行（不加气口）。 */
    private fun bandCost(rows: List<RowBox>, firstInBand: Boolean, rowGap: Int): Int {
        if (rows.isEmpty()) return 0
        return rows.sumOf { it.height } + rowGap * (rows.size - if (firstInBand) 1 else 0)
    }

    /** 装配一页：回填各行 y，表头带在上、正文合计在下；y 轴自页顶 0 起排。 */
    private fun assemblePage(
        index: Int,
        header: List<RowBox>,
        rows: List<RowBox>,
        rowGap: Int,
        oversize: Boolean,
    ): TablePage {
        var y = 0
        val placedHeader = header.map { row ->
            row.copy(y = y).also { y = (y + row.height + rowGap).coerceAtLeast(0) }
        }
        val placedRows = rows.map { row ->
            row.copy(y = y).also { y = (y + row.height + rowGap).coerceAtLeast(0) }
        }
        val yEnd = (y - rowGap).coerceAtLeast(0)
        return TablePage(
            pageIndex = index,
            header = placedHeader,
            rows = placedRows,
            yStart = 0,
            yEnd = yEnd,
            oversize = oversize,
        )
    }
}

/**
 * 分页结果：模型回指 + 版式规格 + 列宽 + 页列；统计由 [TableStats] 派生。
 */
data class TablePagerResult(
    val model: TableModel,
    val spec: TablePageSpec,
    val columnWidths: ColumnWidths,
    val pages: List<TablePage>,
) {
    /** 总页数；空表为 0。 */
    val pageCount: Int get() = pages.size

    /** 派生分页统计。 */
    fun stats(): TableStats = TableStats.of(this)
}
