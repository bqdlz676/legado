package io.legado.app.core.a2.align2

/**
 * 文本对齐与表格化内核（纯计算）。
 *
 * 职责边界：只吃 `String` / `List<String>`，不读文件、不接 IO、不持线程；
 * 分隔符识别 → 列宽对齐 → 跨行单元格合并 → 空列裁剪，四步均为纯函数。
 * 排版渲染（换行、断句、字号）归上层引擎，本件只给列宽与单元格回执。
 */
object Aligner2 {

    /** 候选分隔符：字面量优先，多空白走正则。 */
    private data class Candidate(val kind: DelimKind2, val literal: String?, val regex: Regex?)

    private val candidates: List<Candidate> = listOf(
        Candidate(DelimKind2.TAB, "\t", null),
        Candidate(DelimKind2.COMMA, ",", null),
        Candidate(DelimKind2.PIPE, "|", null),
        Candidate(DelimKind2.SEMICOLON, ";", null),
        Candidate(DelimKind2.MULTI_SPACE, null, Regex("[ ]{2,}")),
    )

    /**
     * 识别行内分隔符：按「字段数与众数一致的行占比」打分，取一致性最高者。
     *
     * @param lines 原始行列表；空白行不参与打分
     * @return 分隔符回执；无任何候选能稳定切出两列以上时返 [DelimKind2.NONE]
     */
    fun detectDelimiter(lines: List<String>): DelimGuess2 {
        val nonBlank = lines.filter { it.isNotBlank() }
        if (nonBlank.isEmpty()) {
            return DelimGuess2(DelimKind2.NONE, "", 0.0, Mark2.INVALID)
        }
        var best: DelimGuess2? = null
        for (candidate in candidates) {
            val counts = nonBlank.map { splitLine(it, candidate).size }
            val mode = counts.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 1
            if (mode < 2) continue
            val consistent = counts.count { it == mode }.toDouble() / nonBlank.size
            val guess = DelimGuess2(
                kind = candidate.kind,
                delimiter = candidate.literal ?: candidate.regex!!.pattern,
                consistency = consistent,
                mark = if (consistent >= 0.9) Mark2.PLAIN else Mark2.ASSUMED,
            )
            if (best == null || guess.consistency > best.consistency) best = guess
        }
        return best ?: DelimGuess2(DelimKind2.NONE, "", 0.0, Mark2.INVALID)
    }

    /** 按候选切单行；正则候选按正则切，字面候选按字符切。 */
    private fun splitLine(line: String, candidate: Candidate): List<String> {
        val regex = candidate.regex
        return if (regex != null) {
            regex.split(line).map { it.trim() }
        } else {
            line.split(candidate.literal!!).map { it.trim() }
        }
    }

    /** 按已识别的分隔符字面量切单行（对外便捷入口）。 */
    fun splitLine(line: String, delimiter: String): List<String> {
        val candidate = candidates.firstOrNull { it.literal == delimiter }
            ?: Candidate(DelimKind2.MULTI_SPACE, null, Regex(delimiter))
        return splitLine(line, candidate)
    }

    /**
     * 裁剪全空列：某列在所有行都为空白即剔除，返回新矩阵与剔除列数。
     */
    fun trimEmptyColumns(rows: List<List<String>>): Pair<List<List<String>>, Int> {
        if (rows.isEmpty()) return emptyList<List<String>>() to 0
        val width = rows.maxOf { it.size }
        val keep = (0 until width).filter { col ->
            rows.any { row -> col < row.size && row[col].isNotBlank() }
        }
        val trimmed = rows.map { row -> keep.map { col -> if (col < row.size) row[col] else "" } }
        return trimmed to (width - keep.size)
    }

    /**
     * 表格化主入口：补齐不齐列 → 裁剪空列 → 列宽测算 → 跨行向上合并 → 回执。
     *
     * @param rows 原始行矩阵；行内字段允许不齐
     * @param style 对齐体例（仅记录口径，补白在 [render] 落地）
     * @param mergeBlanksUp 是否把上方非空单元格向下继承到空白格
     */
    fun align(
        rows: List<List<String>>,
        style: AlignStyle2 = AlignStyle2.LEFT,
        mergeBlanksUp: Boolean = true,
    ): AlignTable2 {
        if (rows.isEmpty()) {
            return AlignTable2(emptyList(), emptyList(), 0, 0, Mark2.INVALID)
        }
        val width = rows.maxOf { it.size }.coerceAtLeast(1)
        val normalized = rows.map { row ->
            (0 until width).map { col -> if (col < row.size) row[col].trim() else "" }
        }
        val (trimmed, trimmedCount) = trimEmptyColumns(normalized)
        if (trimmed.isEmpty() || trimmed.first().isEmpty()) {
            return AlignTable2(emptyList(), emptyList(), trimmedCount, 0, Mark2.INVALID)
        }

        val colWidths = trimmed.first().indices.map { col ->
            trimmed.maxOf { row -> Width2.displayWidth(row[col]) }
        }

        var merged = 0
        val matrix: List<MutableList<AlignCell2>> = trimmed.mapIndexed { r, row ->
            row.mapIndexed { c, text ->
                val above = trimmed.getOrNull(r - 1)?.getOrNull(c)
                val inherited = mergeBlanksUp && text.isBlank() && above != null && above.isNotBlank()
                if (inherited) {
                    merged++
                    AlignCell2(above, spanRows = 2, spanCols = 1, mark = Mark2.ASSUMED)
                } else {
                    AlignCell2(text, spanRows = 1, spanCols = 1, mark = Mark2.PLAIN)
                }
            }.toMutableList()
        }
        // 跨行跨度累加：被继承格的上方格本身也是继承格时，跨度向上叠加上去。
        for (r in 1 until matrix.size) {
            for (c in matrix[r].indices) {
                val cell = matrix[r][c]
                if (cell.mark == Mark2.ASSUMED) {
                    val up = matrix[r - 1][c]
                    matrix[r][c] = cell.copy(spanRows = up.spanRows + 1)
                }
            }
        }

        val tableMark = if (merged > 0) Mark2.ASSUMED else Mark2.PLAIN
        return AlignTable2(
            rows = matrix.map { it.toList() },
            columnWidths = colWidths,
            trimmedEmptyColumns = trimmedCount,
            mergedVertical = merged,
            mark = tableMark,
        )
    }

    /**
     * 把表格回执渲染成等宽文本行；单元格按 [style] 补白到列宽，列间用 [separator] 连接。
     */
    fun render(table: AlignTable2, style: AlignStyle2 = AlignStyle2.LEFT, separator: String = "  "): List<String> {
        return table.rows.map { row ->
            row.mapIndexed { c, cell ->
                Width2.padTo(cell.text, table.columnWidths.getOrElse(c) { 0 }, style)
            }.joinToString(separator)
        }
    }
}
