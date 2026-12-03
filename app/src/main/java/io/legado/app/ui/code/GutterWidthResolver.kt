package io.legado.app.ui.code

/**
 * 行号栏宽度与折行对齐解析器：纯函数、零平台依赖，把总行数、字符单元宽度、栏宽、续行缩进与
 * 视觉行序列换算成栏宽布局单位与续行对齐起点，并把六类边界落成 sealed 拒绝分支。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `TextView` / 绘制度量的纯口径内核，先定位数再算栏宽、
 * 最后给续行对齐偏移；换算规则固定为确定性函数，同输入恒得同输出，不依赖任何 hash 遍历序。
 *
 * 校验顺序固定（任一维度非法即落封闭 sealed 分支，不抛裸异常、不补默认栏宽、不静默裁剪）：
 * 配置闸 → 总行数闸 → 字符宽闸 → 续行缩进闸 → 栏宽闸 → 视觉行归属 / 折行序号闸。
 *
 * 与 WB19 缩进裁决器分工（W22 域区别）：`CodeIndentMachine` 算源码行首空格 / Tab 的显示列数
 * 与缩进层级；本件只在拿到续行缩进列数之后算栏宽与对齐偏移，不识别行首空白，二者互不引用。
 */
object GutterWidthResolver {

    /**
     * 解析入口：按固定校验顺序过闸，合法则产出已解析 / 空态，非法落 [GutterWidthState.Rejected]。
     *
     * @param request 行号栏宽度与对齐请求。
     * @return 已解析 / 空态 / 拒绝三态之一。
     */
    fun resolve(request: GutterWidthRequest): GutterWidthState {
        validateConfig(request.config).let { invalid ->
            if (invalid is GutterWidthState.Rejected) return invalid
        }

        if (request.totalLines < 0) {
            return GutterWidthState.Rejected(
                reason = GutterWidthRejectReason.NEGATIVE_LINE_COUNT,
                detail = "逻辑总行数为负：${request.totalLines}；总行数必须 ≥ 0",
            )
        }

        if (request.charWidth <= 0) {
            return GutterWidthState.Rejected(
                reason = GutterWidthRejectReason.INVALID_CHAR_WIDTH,
                detail = "字符单元宽度 ${request.charWidth} 非正；字符宽必须 > 0",
            )
        }

        if (request.continuationIndent < 0) {
            return GutterWidthState.Rejected(
                reason = GutterWidthRejectReason.NEGATIVE_CONTINUATION_INDENT,
                detail = "续行缩进 ${request.continuationIndent} 列为负；续行缩进必须 ≥ 0 列",
            )
        }

        if (request.gutterColumnWidth < request.charWidth) {
            return GutterWidthState.Rejected(
                reason = GutterWidthRejectReason.COLUMN_WIDTH_SMALLER_THAN_CHAR,
                detail = "行号栏列宽 ${request.gutterColumnWidth} 小于字符宽 " +
                    "${request.charWidth}；栏宽至少要放得下一个行号字符",
            )
        }

        validateRows(request.rows, request.totalLines).let { invalid ->
            if (invalid != null) return invalid
        }

        val (rawDigits, digits, clamped) = resolveDigits(request.totalLines, request.config)
        val gutterWidthUnits = digits * request.charWidth
        val continuationOffsetUnits =
            gutterWidthUnits + request.continuationIndent * request.charWidth

        if (request.totalLines == 0) {
            return GutterWidthState.Empty(
                totalLines = 0,
                digits = digits,
                charWidth = request.charWidth,
                gutterWidthUnits = gutterWidthUnits,
                config = request.config,
            )
        }

        return GutterWidthState.Resolved(
            totalLines = request.totalLines,
            rows = request.rows,
            rawDigits = rawDigits,
            digits = digits,
            digitsClamped = clamped,
            charWidth = request.charWidth,
            gutterWidthUnits = gutterWidthUnits,
            continuationIndent = request.continuationIndent,
            continuationOffsetUnits = continuationOffsetUnits,
            config = request.config,
        )
    }

    /**
     * 校验阈值配置：位宽地板必须 ≥ 1，上限不得小于地板；非法落 [GutterWidthRejectReason.INVALID_CONFIG]。
     *
     * @param config 待校验配置。
     * @return 非法返回拒绝分支；合法返回 null 供链式复用。
     */
    fun validateConfig(config: GutterWidthConfig): GutterWidthState.Rejected? {
        if (config.minDigits < 1) {
            return GutterWidthState.Rejected(
                reason = GutterWidthRejectReason.INVALID_CONFIG,
                detail = "最小位宽 ${config.minDigits} 非法：必须 ≥ 1 位",
            )
        }
        if (config.maxDigits < config.minDigits) {
            return GutterWidthState.Rejected(
                reason = GutterWidthRejectReason.INVALID_CONFIG,
                detail = "位数上限 ${config.maxDigits} 小于地板 ${config.minDigits}；" +
                    "上限必须 ≥ 地板",
            )
        }
        return null
    }

    /**
     * 校验视觉行序列：行号在 `1..totalLines` 内；首行折行序号为 0、续行序号 ≥ 1；续行前必须有
     * 同一逻辑行的首行。行号与折行序号同时非法时落双重越界分支，只越其一走各自单支。
     *
     * @param rows 待校验视觉行序列。
     * @param totalLines 逻辑总行数。
     * @return 非法返回拒绝分支；合法返回 null。
     */
    fun validateRows(
        rows: List<GutterWidthRow>,
        totalLines: Int,
    ): GutterWidthState.Rejected? {
        val headSeen = mutableSetOf<Int>()

        for (row in rows) {
            val lineOutOfBounds = row.lineNumber < 1 || row.lineNumber > totalLines

            var wrapInvalid = false
            if (!row.isContinuation) {
                if (row.wrapIndex != 0) {
                    wrapInvalid = true
                } else {
                    headSeen.add(row.lineNumber)
                }
            } else {
                if (row.wrapIndex < 1) wrapInvalid = true
                if (row.lineNumber !in headSeen) wrapInvalid = true
            }

            when {
                lineOutOfBounds && wrapInvalid -> return GutterWidthState.Rejected(
                    reason = GutterWidthRejectReason.ROW_AND_WRAP_OUT_OF_BOUNDS,
                    detail = "行 ${row.lineNumber} 同时越界（合法区间 1..$totalLines）" +
                        "且折行序号非法：续行=${row.isContinuation}，" +
                        "wrapIndex=${row.wrapIndex}",
                    offendingLine = row.lineNumber,
                )

                lineOutOfBounds -> return GutterWidthState.Rejected(
                    reason = GutterWidthRejectReason.ROW_OUT_OF_BOUNDS,
                    detail = "视觉行归属逻辑行号 ${row.lineNumber} 越界" +
                        "（总行数 $totalLines，合法区间 1..$totalLines）",
                    offendingLine = row.lineNumber,
                )

                wrapInvalid -> return GutterWidthState.Rejected(
                    reason = GutterWidthRejectReason.ILLEGAL_WRAP_INDEX,
                    detail = "行 ${row.lineNumber} 折行序号非法：" +
                        "续行=${row.isContinuation}，wrapIndex=${row.wrapIndex}；" +
                        "首行序号必须为 0，续行序号必须 ≥ 1 且前面有首行",
                    offendingLine = row.lineNumber,
                )
            }
        }
        return null
    }

    /**
     * 位数换算：原始位数先抬到地板、再压到上限；超限只夹取并标记，不拒绝、不丢行。
     *
     * @param totalLines 逻辑总行数。
     * @param config 阈值配置。
     * @return 三元组（原始位数, 落地位宽, 是否被上限夹取）。
     */
    fun resolveDigits(
        totalLines: Int,
        config: GutterWidthConfig,
    ): Triple<Int, Int, Boolean> {
        val rawDigits = if (totalLines <= 0) 1 else digitsOf(totalLines)
        val clamped = rawDigits > config.maxDigits
        val digits = when {
            rawDigits < config.minDigits -> config.minDigits
            rawDigits > config.maxDigits -> config.maxDigits
            else -> rawDigits
        }
        return Triple(rawDigits, digits, clamped)
    }

    /**
     * 正整数的十进制位数：1–9 为 1 位，10–99 为 2 位，依此类推。
     *
     * @param n 待取位数的正整数（≤0 调用方已兜底为 1 位）。
     * @return 十进制位数。
     */
    fun digitsOf(n: Int): Int {
        if (n <= 0) return 1
        var value = n
        var digits = 0
        while (value > 0) {
            digits += 1
            value /= 10
        }
        return digits
    }
}
