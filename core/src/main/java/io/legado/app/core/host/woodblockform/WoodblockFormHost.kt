package io.legado.app.core.host.woodblockform

/**
 * 版式形制宿主：只做纯核算，不读写状态、不触碰平台 API。
 * 所有非法入参走错误码分支返回安全对象，绝不抛异常；除法分母先校验为正，杜绝除零。
 */
object WoodblockFormHost {

    /** 天头占竖向余量的比例。传统雕版天头宽于地脚，天头留给批注与折页，故取 0.6。 */
    private const val TOP_RATIO = 0.6

    /** 地脚占竖向余量的比例，与天头配平为 1.0；地脚窄于天头是版框惯例，不做对半分。 */
    private const val BOTTOM_RATIO = 0.4

    /** 浮点余量容差：小于该值视为贴边，避免浮点尾差把刚好排满的版面误判成越界。 */
    private const val EPSILON = 1e-9

    /** 主入口：按规格核算版式。返回值永远非 null，失败情形由 errorCode 区分。 */
    fun analyze(spec: WoodblockFormSpec): WoodblockFormResult {
        val code = validate(spec)
        if (code != WoodblockFormCode.OK) {
            return fail(code, spec)
        }
        return compute(spec)
    }

    /** 便捷重载：逐项传参，内部仍归一成规格对象，两条入口核算口径完全一致。 */
    fun analyze(frameHeight: Double, frameWidth: Double, rowCount: Int, charsPerLine: Int): WoodblockFormResult {
        return analyze(WoodblockFormSpec(frameHeight, frameWidth, rowCount, charsPerLine))
    }

    /** 批量核算：逐条独立判定，单条失败不拖累其余条目，供版式普查台账使用。 */
    fun analyzeAll(specs: List<WoodblockFormSpec>): List<WoodblockFormResult> {
        return specs.map { analyze(it) }
    }

    /** 两版对比：逐项取差，aMoreCapable 仅在 a 容量更大时为真，避免单看字格误判版面。 */
    fun compare(a: WoodblockFormResult, b: WoodblockFormResult): WoodblockFormCompare {
        val capacityDelta = a.capacity - b.capacity
        val cellWidthDelta = a.cell.cellWidth - b.cell.cellWidth
        val cellHeightDelta = a.cell.cellHeight - b.cell.cellHeight
        val topMarginDelta = a.topMargin - b.topMargin
        val blankRatioDelta = a.blankRatio - b.blankRatio
        return WoodblockFormCompare(
            capacityDelta = capacityDelta,
            cellWidthDelta = cellWidthDelta,
            cellHeightDelta = cellHeightDelta,
            topMarginDelta = topMarginDelta,
            blankRatioDelta = blankRatioDelta,
            aMoreCapable = capacityDelta > 0
        )
    }

    /** 版式述要：把核算结果压成一句可读说明，非法条目也给出定位，供台账与看板展示。 */
    fun describe(result: WoodblockFormResult): String {
        if (!result.valid) {
            return "版式未通过：${result.message}"
        }
        return "版框 ${result.frameHeight}×${result.frameWidth}，${result.rowCount} 行每行 " +
            "${result.charsPerLine} 字，可容 ${result.capacity} 字，天头 ${result.topMargin}，地脚 ${result.bottomMargin}"
    }

    /** 入参校验：按高、宽、行、字顺序定位首个非法项；NaN 与无穷一并归入非法，不参与除法。 */
    private fun validate(spec: WoodblockFormSpec): Int {
        if (!spec.frameHeight.isFinite() || spec.frameHeight <= 0.0) {
            return WoodblockFormCode.BAD_HEIGHT
        }
        if (!spec.frameWidth.isFinite() || spec.frameWidth <= 0.0) {
            return WoodblockFormCode.BAD_WIDTH
        }
        if (spec.rowCount <= 0) {
            return WoodblockFormCode.BAD_ROWS
        }
        if (spec.charsPerLine <= 0) {
            return WoodblockFormCode.BAD_CHARS
        }
        return WoodblockFormCode.OK
    }

    /** 通过校验后的几何核算；此处分母已保证为正，除零不可能发生。 */
    private fun compute(spec: WoodblockFormSpec): WoodblockFormResult {
        val cellWidth = spec.frameWidth / spec.charsPerLine
        // 字格取方形：宽向已定字格宽，高向沿用同尺，避免长方格子把竖排文字挤变形。
        val cellHeight = cellWidth
        val cellArea = cellWidth * cellHeight
        val textBlockHeight = spec.rowCount * cellHeight
        val leftover = spec.frameHeight - textBlockHeight

        if (leftover < -EPSILON) {
            // 方形字格总高压过版框高，行格出了边栏；余量记零，交由上游缩字格或增版高。
            return overflow(spec, cellWidth, cellHeight, cellArea, textBlockHeight)
        }

        val safeLeftover = if (leftover < 0.0) 0.0 else leftover
        val topMargin = safeLeftover * TOP_RATIO
        val bottomMargin = safeLeftover * BOTTOM_RATIO
        val capacity = spec.rowCount * spec.charsPerLine
        val frameArea = spec.frameHeight * spec.frameWidth
        val occupiedArea = capacity * cellArea
        // 留白率 = 版框内未被字格覆盖的面积占比；frameArea 已校验为正，此处不除零。
        val blankRatio = if (frameArea > 0.0) 1.0 - occupiedArea / frameArea else 0.0

        return WoodblockFormResult(
            valid = true,
            errorCode = WoodblockFormCode.OK,
            message = "版式核算通过",
            frameHeight = spec.frameHeight,
            frameWidth = spec.frameWidth,
            rowCount = spec.rowCount,
            charsPerLine = spec.charsPerLine,
            cell = WoodblockFormCell(cellWidth, cellHeight, cellArea),
            capacity = capacity,
            textBlockHeight = textBlockHeight,
            topMargin = topMargin,
            bottomMargin = bottomMargin,
            leftoverHeight = safeLeftover,
            frameArea = frameArea,
            occupiedArea = occupiedArea,
            blankRatio = blankRatio
        )
    }

    /** 高向越界分支：字格与文本高仍给出供诊断，但余量归零、valid 置否。 */
    private fun overflow(
        spec: WoodblockFormSpec,
        cellWidth: Double,
        cellHeight: Double,
        cellArea: Double,
        textBlockHeight: Double
    ): WoodblockFormResult {
        return WoodblockFormResult(
            valid = false,
            errorCode = WoodblockFormCode.HEIGHT_OVERFLOW,
            message = "方形字格总高超出版框高，请缩字格或增版高",
            frameHeight = spec.frameHeight,
            frameWidth = spec.frameWidth,
            rowCount = spec.rowCount,
            charsPerLine = spec.charsPerLine,
            cell = WoodblockFormCell(cellWidth, cellHeight, cellArea),
            capacity = spec.rowCount * spec.charsPerLine,
            textBlockHeight = textBlockHeight,
            topMargin = 0.0,
            bottomMargin = 0.0,
            leftoverHeight = 0.0,
            frameArea = spec.frameHeight * spec.frameWidth,
            occupiedArea = 0.0,
            blankRatio = 0.0
        )
    }

    /** 入参非法分支：几何量全部落安全零值，message 带错误码释义，便于回执分流。 */
    private fun fail(code: Int, spec: WoodblockFormSpec): WoodblockFormResult {
        val message = when (code) {
            WoodblockFormCode.BAD_HEIGHT -> "版框高非法：需为有限正值"
            WoodblockFormCode.BAD_WIDTH -> "版框宽非法：需为有限正值"
            WoodblockFormCode.BAD_ROWS -> "行数非法：需为正整数"
            WoodblockFormCode.BAD_CHARS -> "每行字数非法：需为正整数"
            else -> "形制入参非法"
        }
        return WoodblockFormResult(
            valid = false,
            errorCode = code,
            message = message,
            frameHeight = spec.frameHeight,
            frameWidth = spec.frameWidth,
            rowCount = spec.rowCount,
            charsPerLine = spec.charsPerLine,
            cell = WoodblockFormCell(0.0, 0.0, 0.0),
            capacity = 0,
            textBlockHeight = 0.0,
            topMargin = 0.0,
            bottomMargin = 0.0,
            leftoverHeight = 0.0,
            frameArea = 0.0,
            occupiedArea = 0.0,
            blankRatio = 0.0
        )
    }
}
