package io.legado.app.core.text.layout.columnindex

/**
 * 列内行定位结果：章内列号 + 该列承载的行区间（1 基闭区间），边界留痕。
 *
 * 〔口径〕colNo <1 钳到首列、>colCount 钳到末列，统一标 [clamped]；末列不满
 * （lineCount 除不尽 linePerCol）时末列行数少于 linePerCol，标 [shortLast]，
 * 末列行数 = lineCount − 前列已占行数，必须与本章总行数对账，不许少算。
 * 竖排下「行」是横的、「列」是竖的，本件只做行列换算，不翻视口方位。
 *
 * @property colNo 钳后章内列号（1 基）；非法章为 0。
 * @property startLine 该列首行号（接 [ColSpan.firstLine] 起算）。
 * @property endLine 该列末行号（≥ [startLine]）。
 * @property rowsInCol 该列实际承载行数。
 * @property clamped 入参列号越界被钳到首 / 末列。
 * @property shortLast 命中末列且末列行数少于每列行数上限。
 * @property invalid 所属章列信息非法，无有效行区间。
 */
data class InColumn(
    val colNo: Int,
    val startLine: Long,
    val endLine: Long,
    val rowsInCol: Long,
    val clamped: Boolean,
    val shortLast: Boolean,
    val invalid: Boolean,
) {

    companion object {

        /**
         * 由章内列信息反查某列的行区间。
         *
         * @param span 章内列信息。
         * @param colNo 待查章内列号（1 基）。
         */
        fun inColumn(span: ColSpan, colNo: Int): InColumn {
            if (span.invalid) {
                // 非法章无行位可落：给零区间占位，上层按坏章兜底，不抛。
                return InColumn(colNo = 0, startLine = 0L, endLine = 0L, rowsInCol = 0L,
                    clamped = false, shortLast = false, invalid = true)
            }

            var target = colNo
            var clamped = false
            if (target < 1) {
                target = 1
                clamped = true
            }
            if (target > span.colCount) {
                target = span.colCount
                clamped = true
            }

            val rowsBefore = (target - 1).toLong() * span.linePerCol
            val rowsInCol = if (target == span.colCount) {
                // 末列吃余数：总行数减去前列已占，除不尽时自然短一截。
                span.lineCount - rowsBefore
            } else {
                span.linePerCol.toLong()
            }
            val startLine = span.firstLine.toLong() + rowsBefore
            val endLine = startLine + rowsInCol - 1
            val shortLast = target == span.colCount && rowsInCol < span.linePerCol

            return InColumn(
                colNo = target,
                startLine = startLine,
                endLine = endLine,
                rowsInCol = rowsInCol,
                clamped = clamped,
                shortLast = shortLast,
                invalid = false,
            )
        }
    }
}
