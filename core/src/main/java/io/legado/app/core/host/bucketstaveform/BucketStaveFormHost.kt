package io.legado.app.core.host.bucketstaveform

import kotlin.math.ceil

/**
 * 桶身形制裁决器：由口径/底径/桶高推出板条数、单板弧长与盛水容量。
 * 设计约束（本单铁律）：越界一律返回错误码与默认对象，不抛异常；
 * 一切除法先检查分母，杜绝除零；NaN 与无穷在有限性检查处先行拦截。
 */
class BucketFormHost {

    /**
     * 主入口：整段形制判定。
     * 计算顺序：先有限性 → 再上下限 → 再倒挂形态 → 最后才进入几何计算。
     * 为什么先校验后计算：非法值一旦参与平方、除法就可能产生 NaN 或无穷扩散，
     * 提前落码能把错误封在第一道闸内。
     */
    fun evaluate(input: BucketFormInput): BucketFormResult {
        val top = input.topDiameter
        val bottom = input.bottomDiameter
        val height = input.height

        if (!isFinite(top)) {
            return fail(BucketFormCode.ERR_TOP_NOT_FINITE, "顶口径非有限值，无法定板")
        }
        if (!isFinite(bottom)) {
            return fail(BucketFormCode.ERR_BOTTOM_NOT_FINITE, "底径非有限值，无法定板")
        }
        if (!isFinite(height)) {
            return fail(BucketFormCode.ERR_HEIGHT_NOT_FINITE, "桶高非有限值，无法定容量")
        }

        if (top > BucketFormLimits.MAX_DIAMETER_CM ||
            bottom > BucketFormLimits.MAX_DIAMETER_CM ||
            height > BucketFormLimits.MAX_HEIGHT_CM
        ) {
            return fail(BucketFormCode.ERR_OVER_LIMIT, "尺寸超出工艺上限，按巨型桶拒收")
        }
        if (top < BucketFormLimits.MIN_DIAMETER_CM ||
            bottom < BucketFormLimits.MIN_DIAMETER_CM ||
            height < BucketFormLimits.MIN_HEIGHT_CM
        ) {
            return fail(BucketFormCode.ERR_UNDER_LIMIT, "尺寸低于工艺下限，不成桶形")
        }
        if (top < bottom) {
            return fail(BucketFormCode.ERR_INVERTED_TAPER, "口小底大，形制倒挂，不予落板")
        }

        // 板条数按上口周长分摊单板最大料宽：周长越长板越多，保证每块板弧弯量可控。
        val topCircumference = BucketFormLimits.PI * top
        val rawCount = topCircumference / BucketFormLimits.MAX_STAVE_WIDTH_CM
        var staveCount = ceil(rawCount).toInt()
        if (staveCount < BucketFormLimits.MIN_STAVE_COUNT) {
            // 小口径桶周长不足三块板宽时，仍至少留三块，闭合结构不能省板。
            staveCount = BucketFormLimits.MIN_STAVE_COUNT
        }

        // 单板弧长 = 对应口/底周长 ÷ 板条数；分母已被下限保护，不会除零。
        val topArc = safeDivide(topCircumference, staveCount.toDouble())
        val bottomCircumference = BucketFormLimits.PI * bottom
        val bottomArc = safeDivide(bottomCircumference, staveCount.toDouble())

        // 盛水容量按圆台体积公式 V = πh/12 · (D² + Dd + d²)，D 为上口、d 为底径。
        // 为什么用圆台而非圆柱：木桶上宽下窄，圆柱公式会高估中段偏小的桶身容积。
        val volumeCm3 = BucketFormLimits.PI * height / 12.0 *
            (top * top + top * bottom + bottom * bottom)
        val capacityLiter = volumeCm3 / BucketFormLimits.CM3_PER_LITER

        return BucketFormResult(
            staveCount = staveCount,
            topArcLength = topArc,
            bottomArcLength = bottomArc,
            capacityLiter = capacityLiter,
            errorCode = BucketFormCode.OK,
            message = "形制成立：$staveCount 块板围合",
        )
    }

    /** 有限性判定：NaN 与正负无穷都视为非法，几何公式只接受实数。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    /** 安全除法：分母非正或非有限时回退 0.0，保证调用处不会触发除零异常。 */
    private fun safeDivide(numerator: Double, denominator: Double): Double {
        if (!isFinite(denominator) || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }

    /** 统一构造失败对象：数值字段给 0/默认，绝不返回 null，message 说明落码原因。 */
    private fun fail(code: Int, message: String): BucketFormResult {
        return BucketFormResult(
            staveCount = 0,
            topArcLength = 0.0,
            bottomArcLength = 0.0,
            capacityLiter = 0.0,
            errorCode = code,
            message = message,
        )
    }
}
