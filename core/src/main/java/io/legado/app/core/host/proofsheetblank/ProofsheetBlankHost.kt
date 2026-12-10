package io.legado.app.core.host.proofsheetblank

/**
 * 校样兜底宿主：把六种病态输入纠正为确定的安全版面。
 * 判定优先级自上而下：全 NaN → 空版框 → 零行数 → 负版宽 → 极巨超限 → 极微下限。
 * 优先级写死是因为病态输入可能同时命中多类，先归最严重的一类，避免处置口径漂移。
 *
 * 收口取舍：病态类别按严重度自上而下短路命中，多重命中归最严重一类；几何与行数字号闭区间 [下限, 上限]，端点等号归正常、越界才钳制；非有限值先回下限再夹区间，杜绝 NaN 流出；负版宽先翻正再钳；全空类整体回落默认版面；正常条目原样回带、不标修复；任何入参组合不抛异常。
 */
object ProofsheetBlankHost {

    /** 默认版面：常规版框 240×150，20 行、每行 20 字，作为无参考时的回落口径。 */
    private const val DEFAULT_H = 240.0
    private const val DEFAULT_W = 150.0
    private const val DEFAULT_ROWS = 20
    private const val DEFAULT_CHARS = 20

    /** 上限：超高超宽版片与过密行数字号都先钳到上限，防止台账尺寸失控。 */
    private const val UPPER_H = 2000.0
    private const val UPPER_W = 1000.0
    private const val ROW_UPPER = 200
    private const val CHARS_UPPER = 100

    /** 下限：几何尺寸低于该值视为无意义微值，钳到下限；行数字号下限为 1。 */
    private const val LOWER = 0.5
    private const val ROW_LOWER = 1
    private const val CHARS_LOWER = 1

    /** 总入口：识别病态类别并返回纠正后的确定对象，任何入参组合都不抛异常。 */
    fun resolve(
        frameHeight: Double,
        frameWidth: Double,
        rowCount: Int,
        charsPerLine: Int
    ): ProofsheetBlankResult {
        val kind = classify(frameHeight, frameWidth, rowCount, charsPerLine)
        return restore(kind, frameHeight, frameWidth, rowCount, charsPerLine)
    }

    /** 六类兜底的直连工厂：测试与看板可按类别直接取确定样本，不必构造病态入参。 */
    fun emptyFrame(): ProofsheetBlankResult = resolve(0.0, 0.0, 0, 0)

    fun zeroRows(): ProofsheetBlankResult = resolve(DEFAULT_H, DEFAULT_W, 0, DEFAULT_CHARS)

    fun negativeWidth(): ProofsheetBlankResult = resolve(DEFAULT_H, -DEFAULT_W, DEFAULT_ROWS, DEFAULT_CHARS)

    fun allNan(): ProofsheetBlankResult = resolve(Double.NaN, Double.NaN, 0, 0)

    fun oversized(): ProofsheetBlankResult = resolve(5000.0, 3000.0, 300, 150)

    fun tiny(): ProofsheetBlankResult = resolve(0.01, 0.01, DEFAULT_ROWS, DEFAULT_CHARS)

    /** 兜底默认版面直取：与全 NaN/空框回落口径一致，供无参考输入时直接复用。 */
    fun safeDefaults(): ProofsheetBlankResult = defaults(BlankKind.NORMAL, "复用默认版面口径")

    /** 结果述要：把类别与安全尺寸压成一句可读说明，台账与看板可直接展示。 */
    fun describe(result: ProofsheetBlankResult): String {
        return "${result.kind.label}：版框 ${result.frameHeight}×${result.frameWidth}，" +
            "${result.rowCount} 行每行 ${result.charsPerLine} 字，restored=${result.restored}"
    }

    /** 批量体检：统计正常/兜底/修复/钳制/回落默认条数，并点名最严重的兜底类别。 */
    fun audit(results: List<ProofsheetBlankResult>): BlankAudit {
        val normal = results.count { it.kind == BlankKind.NORMAL }
        val restored = results.count { it.restored }
        val clamp = results.count {
            it.kind == BlankKind.OVERSIZED || it.kind == BlankKind.TINY
        }
        val defaultReused = results.count {
            it.kind == BlankKind.EMPTY_FRAME ||
                it.kind == BlankKind.ALL_NAN ||
                it.kind == BlankKind.ZERO_ROWS
        }
        val worst = results.maxByOrNull { it.kind.code }?.kind?.label ?: ""
        return BlankAudit(
            total = results.size,
            normalCount = normal,
            fallbackCount = results.size - normal,
            restoredCount = restored,
            clampCount = clamp,
            defaultCount = defaultReused,
            worstKind = worst
        )
    }

    /** 尺寸行：单行结果的宽高与行字号串，供清单紧凑展示。 */
    fun dimensionLine(result: ProofsheetBlankResult): String {
        return "${result.frameHeight}×${result.frameWidth} / " +
            "${result.rowCount}×${result.charsPerLine}"
    }

    /** 是否可直接付印：仅正常条目且未经过修复；兜底条目即使已钳制也需复核后再用。 */
    fun printable(result: ProofsheetBlankResult): Boolean {
        return result.kind == BlankKind.NORMAL && !result.restored
    }

    /** 类别识别：按严重度自上而下短路命中，与类注释优先级一致。 */
    private fun classify(h: Double, w: Double, rows: Int, chars: Int): BlankKind {
        if (h.isNaN() && w.isNaN() && rows <= 0 && chars <= 0) {
            return BlankKind.ALL_NAN
        }
        if (h <= 0.0 && w <= 0.0) {
            return BlankKind.EMPTY_FRAME
        }
        if (rows <= 0) {
            return BlankKind.ZERO_ROWS
        }
        if (w < 0.0) {
            return BlankKind.NEG_WIDTH
        }
        if (h > UPPER_H || w > UPPER_W || rows > ROW_UPPER || chars > CHARS_UPPER) {
            return BlankKind.OVERSIZED
        }
        if (h < LOWER || w < LOWER) {
            return BlankKind.TINY
        }
        return BlankKind.NORMAL
    }

    /** 按类别把原始入参纠正为安全口径；正常条目原样回带，其余条目逐项钳制或补默认。 */
    private fun restore(
        kind: BlankKind,
        h: Double,
        w: Double,
        rows: Int,
        chars: Int
    ): ProofsheetBlankResult {
        when (kind) {
            BlankKind.ALL_NAN -> return defaults(kind, "双尺寸 NaN 且整型为空，整体回落默认版面")
            BlankKind.EMPTY_FRAME -> return defaults(kind, "版框高宽皆非正，空版框回落默认版面")
            else -> Unit
        }

        val safeWidth = if (w < 0.0) absValue(w) else w
        val safeRows = if (rows <= 0) DEFAULT_ROWS else rows
        val clampedH = clampDouble(h, LOWER, UPPER_H)
        val clampedW = clampDouble(safeWidth, LOWER, UPPER_W)
        val clampedRows = clampInt(safeRows, ROW_LOWER, ROW_UPPER)
        val clampedChars = clampInt(chars, CHARS_LOWER, CHARS_UPPER)

        val message = when (kind) {
            BlankKind.ZERO_ROWS -> "零行数已补为默认行数，其余尺寸按口径钳制"
            BlankKind.NEG_WIDTH -> "负版宽取绝对值后钳制"
            BlankKind.OVERSIZED -> "极巨尺寸逐项钳到上限"
            BlankKind.TINY -> "极微尺寸钳到下限"
            BlankKind.NORMAL -> "入参在正常口径内"
            else -> "兜底处置完成"
        }
        return ProofsheetBlankResult(
            kind = kind,
            frameHeight = clampedH,
            frameWidth = clampedW,
            rowCount = clampedRows,
            charsPerLine = clampedChars,
            restored = kind != BlankKind.NORMAL,
            message = message
        )
    }

    /** 全空类兜底：高宽行数字号一并回到默认版面，保证下游拿到可排版的安全值。 */
    private fun defaults(kind: BlankKind, message: String): ProofsheetBlankResult {
        return ProofsheetBlankResult(
            kind = kind,
            frameHeight = DEFAULT_H,
            frameWidth = DEFAULT_W,
            rowCount = DEFAULT_ROWS,
            charsPerLine = DEFAULT_CHARS,
            restored = true,
            message = message
        )
    }

    /** 绝对值：负值版宽先翻正再钳制，避免负宽流入面积核算。 */
    private fun absValue(v: Double): Double = if (v < 0.0) -v else v

    /** 双精度钳制：非有限值（NaN/无穷）先回下限，再夹到上下限之间，杜绝 NaN 流出。 */
    private fun clampDouble(v: Double, lower: Double, upper: Double): Double {
        if (!v.isFinite()) return lower
        if (v < lower) return lower
        if (v > upper) return upper
        return v
    }

    /** 整型钳制：行数字号越界先夹到边界，保证排版行数始终为正整数。 */
    private fun clampInt(v: Int, lower: Int, upper: Int): Int {
        if (v < lower) return lower
        if (v > upper) return upper
        return v
    }
}
