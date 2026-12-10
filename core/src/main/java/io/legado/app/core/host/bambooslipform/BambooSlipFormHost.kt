package io.legado.app.core.host.bambooslipform

import kotlin.math.floor

/**
 * 简形载字计算宿主。
 *
 * 设计取舍：所有越界情形都返回带错误码的确定对象，不抛异常；
 * 这样批量汇总时一枚坏简不会拖垮整批，上层按错误码过滤即可。
 */
class BambooSlipFormHost {

    /**
     * 主入口：由简长、简宽、字径推算单简载字。
     *
     * 适用条件：三个尺寸均为实数厘米；几何估算，不考虑书体与编绳实占。
     * 计算顺序：先验数（NaN/Inf），再验正负，再验字径与简身的相对大小，
     * 最后验极巨极微，任一步失败即回落零值并带对应错误码。
     */
    fun evaluate(input: SlipFormInput): SlipFormResult {
        val code = validate(input.lengthCm, input.widthCm, input.charDiameterCm)
        if (code != SlipFormCode.OK) {
            return SlipFormResult(
                rowsPerSlip = SlipFormMetric.FALLBACK_ROWS,
                charsPerRow = SlipFormMetric.FALLBACK_PER_ROW,
                totalChars = 0,
                errorCode = code,
                message = messageFor(code)
            )
        }
        val perRow = charsPerRow(input.widthCm, input.charDiameterCm)
        val rows = rowsPerSlip(input.lengthCm, input.charDiameterCm)
        val total = perRow * rows
        return SlipFormResult(rows, perRow, total, SlipFormCode.OK, "成形")
    }

    /** 批量入口：逐枚估算，坏简随结果带错误码，不中断整批。 */
    fun evaluateBatch(inputs: List<SlipFormInput>): List<SlipFormResult> {
        return inputs.map { evaluate(it) }
    }

    /**
     * 每行字数：可书宽除去两侧边距后，按字径取整向下。
     *
     * 为什么向下取整：排不下完整一字的余量不能折算成半字，古籍计数向来整字计。
     */
    fun charsPerRow(widthCm: Double, diameterCm: Double): Int {
        val side = diameterCm * SlipFormMetric.SIDE_MARGIN_RATIO
        val usable = widthCm - side * 2.0
        if (usable <= 0.0) return 0
        return floor(usable / diameterCm).toInt().coerceAtLeast(0)
    }

    /**
     * 单简行数：可书长除去上下边距后，按“字径 × 行距系数”取整向下。
     *
     * 行距系数大于一字径，是为行间留出透气空隙；同理余量不足整行即舍。
     */
    fun rowsPerSlip(lengthCm: Double, diameterCm: Double): Int {
        val top = diameterCm * SlipFormMetric.TOP_MARGIN_RATIO
        val usable = lengthCm - top * 2.0
        val rowPitch = diameterCm * SlipFormMetric.LINE_SPACING_RATIO
        if (usable <= 0.0 || rowPitch <= 0.0) return 0
        return floor(usable / rowPitch).toInt().coerceAtLeast(0)
    }

    /** 几何中间量：把边距、可书面、行 pitch 归集到一处，供密度复核。 */
    fun geometry(input: SlipFormInput): SlipFormGeometry {
        val side = input.charDiameterCm * SlipFormMetric.SIDE_MARGIN_RATIO
        val top = input.charDiameterCm * SlipFormMetric.TOP_MARGIN_RATIO
        return SlipFormGeometry(
            sideMarginCm = side,
            topMarginCm = top,
            usableWidthCm = input.widthCm - side * 2.0,
            usableLengthCm = input.lengthCm - top * 2.0,
            rowPitchCm = input.charDiameterCm * SlipFormMetric.LINE_SPACING_RATIO
        )
    }

    /** 可书宽：剥去两侧边距；越界时返回非正由上层判废。 */
    fun usableWidth(widthCm: Double, diameterCm: Double): Double {
        val side = diameterCm * SlipFormMetric.SIDE_MARGIN_RATIO
        return widthCm - side * 2.0
    }

    /** 可书长：剥去上下边距；越界时返回非正由上层判废。 */
    fun usableLength(lengthCm: Double, diameterCm: Double): Double {
        val top = diameterCm * SlipFormMetric.TOP_MARGIN_RATIO
        return lengthCm - top * 2.0
    }

    /** 行 pitch：字径乘行距系数，行距系数留三成透气空隙，纵向篇幅按此估算，避免上下行墨色相浸。 */
    fun rowPitch(diameterCm: Double): Double {
        return diameterCm * SlipFormMetric.LINE_SPACING_RATIO
    }

    /**
     * 逐级校验，返回首个失败的错误码；全部通过返回 OK。
     *
     * 校验次序即错误优先级：数无效先于正负无效，尺寸相对关系先于量级越界。
     */
    private fun validate(lengthCm: Double, widthCm: Double, diameterCm: Double): Int {
        if (!isFiniteNumber(lengthCm) || !isFiniteNumber(widthCm) || !isFiniteNumber(diameterCm)) {
            return SlipFormCode.NOT_A_NUMBER
        }
        if (lengthCm <= 0.0) return SlipFormCode.LENGTH_NON_POSITIVE
        if (widthCm <= 0.0) return SlipFormCode.WIDTH_NON_POSITIVE
        if (diameterCm <= 0.0) return SlipFormCode.DIAMETER_NON_POSITIVE
        if (diameterCm > widthCm) return SlipFormCode.DIAMETER_TOO_WIDE
        if (diameterCm > lengthCm) return SlipFormCode.DIAMETER_TOO_LONG
        if (lengthCm > SlipFormMetric.MAX_CM || widthCm > SlipFormMetric.MAX_CM) {
            return SlipFormCode.OVERSIZED
        }
        if (diameterCm < SlipFormMetric.MIN_CM) return SlipFormCode.UNDERSIZED
        return SlipFormCode.OK
    }

    /** NaN 与正负无穷都视为不可计算；普通有限实数放行。 */
    private fun isFiniteNumber(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    /** 简身面积：长乘宽；输入非有限或非正时记 0，供密度分母用。 */
    fun areaOf(input: SlipFormInput): Double {
        if (!isFiniteNumber(input.lengthCm) || !isFiniteNumber(input.widthCm)) return 0.0
        if (input.lengthCm <= 0.0 || input.widthCm <= 0.0) return 0.0
        return input.lengthCm * input.widthCm
    }

    /** 载字密度：每平方厘米载字数；面积为零时记 0，避免除零。 */
    fun densityOf(result: SlipFormResult, input: SlipFormInput): Double {
        val area = areaOf(input)
        if (area <= 0.0 || !result.isValid) return 0.0
        return result.totalChars.toDouble() / area
    }

    /** 结果到人话描述：成形给行数与字数，越界给错误标签。 */
    fun describe(result: SlipFormResult): String {
        return if (result.isValid) {
            "${result.rowsPerSlip} 行 × ${result.charsPerRow} 字，共 ${result.totalChars} 字"
        } else {
            "越界：${result.errorLabel}（${result.message}）"
        }
    }

    /** 错误码到人话说明的映射，集中一处便于将来改文案不动算法。 */
    private fun messageFor(code: Int): String {
        return when (code) {
            SlipFormCode.NOT_A_NUMBER -> "输入含 NaN 或无穷大"
            SlipFormCode.LENGTH_NON_POSITIVE -> "简长必须为正"
            SlipFormCode.WIDTH_NON_POSITIVE -> "简宽必须为正"
            SlipFormCode.DIAMETER_NON_POSITIVE -> "字径必须为正"
            SlipFormCode.DIAMETER_TOO_WIDE -> "字径宽于简宽"
            SlipFormCode.DIAMETER_TOO_LONG -> "字径长于简长"
            SlipFormCode.OVERSIZED -> "尺寸超出极巨上限"
            SlipFormCode.UNDERSIZED -> "字径小于极微下限"
            else -> "未知越界"
        }
    }
}
