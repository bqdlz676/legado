package io.legado.app.core.host.bucketstaveform

/** 桶身形制派生统计值：在 Host 产出的形制结果上再算一组工艺参考量，不反向改写结果。 */
data class BucketFormStatsSummary(
    val meanDiameter: Double,
    val taperDifference: Double,
    val diameterHeightRatio: Double,
    val bottomAreaCm2: Double,
    val capacityPerStave: Double,
    val isValid: Boolean,
)

/**
 * 形制统计器。
 * 为什么统计与主计算分开：Host 只对单次入参落几何值，Stats 负责给验收与排序环节
 * 提供派生量；拆开后改公式不会互相牵动，也便于单测逐条核对派生口径。
 */
class BucketFormStats {

    /**
     * 由单次形制结果派生统计值。
     * 入参非法时 isValid 置 false，派生量回退 0.0，避免用失败结果反推比例。
     */
    fun summarize(result: BucketFormResult, input: BucketFormInput): BucketFormStatsSummary {
        if (result.errorCode != BucketFormCode.OK) {
            return BucketFormStatsSummary(
                meanDiameter = 0.0,
                taperDifference = 0.0,
                diameterHeightRatio = 0.0,
                bottomAreaCm2 = 0.0,
                capacityPerStave = 0.0,
                isValid = false,
            )
        }

        val meanDiameter = (input.topDiameter + input.bottomDiameter) / 2.0
        // 口径减底径即收分差：正值代表上宽下窄，是木桶稳定持水的常见形态。
        val taperDifference = input.topDiameter - input.bottomDiameter
        // 径高比取平均直径比桶高，比值过大显矮胖、过小显瘦高，供选桶型参考。
        val diameterHeightRatio = safeDivide(meanDiameter, input.height)
        // 底面积按圆面积算，用于和容量对照检查是否出现容积与底面积背离。
        val bottomArea = BucketFormLimits.PI * input.bottomDiameter * input.bottomDiameter / 4.0
        // 单板分摊容量：总容量按板条数均分，板越多单板承重越小。
        val capacityPerStave = safeDivide(result.capacityLiter, result.staveCount.toDouble())

        return BucketFormStatsSummary(
            meanDiameter = meanDiameter,
            taperDifference = taperDifference,
            diameterHeightRatio = diameterHeightRatio,
            bottomAreaCm2 = bottomArea,
            capacityPerStave = capacityPerStave,
            isValid = true,
        )
    }

    /**
     * 批量汇总：统计一批形制结果中成立的数量与平均容量。
     * 为什么做幂等累加：同一份清单重复调用两次应得到相同汇总，
     * 汇总函数内部不依赖外部可变状态，避免多次翻页后口径漂移。
     */
    fun batchSummary(results: List<BucketFormResult>): BatchFormSummary {
        var validCount = 0
        var totalCapacity = 0.0
        var maxCapacity = 0.0
        for (item in results) {
            if (item.errorCode == BucketFormCode.OK) {
                validCount += 1
                totalCapacity += item.capacityLiter
                if (item.capacityLiter > maxCapacity) {
                    maxCapacity = item.capacityLiter
                }
            }
        }
        val averageCapacity = safeDivide(totalCapacity, validCount.toDouble())
        return BatchFormSummary(
            totalCount = results.size,
            validCount = validCount,
            averageCapacityLiter = averageCapacity,
            maxCapacityLiter = maxCapacity,
        )
    }

    /**
     * 几何复核报告：把周长、单板面宽、收分比等可回源的几何量一次性算出。
     * 为什么单列报告：验收环节需要对照“板条数怎么来的、容量分摊到板是多少”，
     * 这些量不进主结果，避免 Host 返回对象过胖。
     */
    fun geometryReport(result: BucketFormResult, input: BucketFormInput): FormGeometryReport {
        if (result.errorCode != BucketFormCode.OK) {
            return FormGeometryReport(
                topCircumference = 0.0,
                bottomCircumference = 0.0,
                staveFaceArea = 0.0,
                capacityPerStaveLiter = 0.0,
                taperRatio = 0.0,
                arcMargin = 0.0,
            )
        }
        val topCircumference = BucketFormLimits.PI * input.topDiameter
        val bottomCircumference = BucketFormLimits.PI * input.bottomDiameter
        // 单板外露面宽按上口弧长近似，用于校核选板料宽是否够用。
        val staveFaceArea = result.topArcLength * input.height
        val capacityPerStave = safeDivide(result.capacityLiter, result.staveCount.toDouble())
        // 收分比 = 口径差 / 口径，比值越大桶身外张越明显。
        val taperRatio = safeDivide(
            input.topDiameter - input.bottomDiameter,
            input.topDiameter
        )
        // 弧面余量 = 单板最大料宽减上口弧长，正值说明料宽有余量。
        val arcMargin = BucketFormLimits.MAX_STAVE_WIDTH_CM - result.topArcLength
        return FormGeometryReport(
            topCircumference = topCircumference,
            bottomCircumference = bottomCircumference,
            staveFaceArea = staveFaceArea,
            capacityPerStaveLiter = capacityPerStave,
            taperRatio = taperRatio,
            arcMargin = arcMargin,
        )
    }

    /** 生成一句形制说明文本：失败时落码原因，成功时给板数与容量，便于日志留痕。 */
    fun describe(result: BucketFormResult): String {
        return if (result.errorCode == BucketFormCode.OK) {
            "板 ${result.staveCount} 块 · 容量 ${String.format("%.2f", result.capacityLiter)} 升"
        } else {
            "拒收：${result.message}"
        }
    }

    /** 校核单板料宽是否在允许范围内：弧长为正且不超最大料宽即合格。 */
    fun widthAcceptable(result: BucketFormResult): Boolean {
        if (result.errorCode != BucketFormCode.OK) {
            return false
        }
        return result.topArcLength > 0.0 &&
            result.topArcLength <= BucketFormLimits.MAX_STAVE_WIDTH_CM + 1e-9
    }

    /**
     * 只读校验入参首项错误码：与 Host 判定口径一致，但不落几何值。
     * 为什么重复一份轻量校验：调用方在算板之前想先预检合法性，不必构造完整结果。
     */
    fun validateCode(input: BucketFormInput): Int {
        if (!input.topDiameter.isFinite()) return BucketFormCode.ERR_TOP_NOT_FINITE
        if (!input.bottomDiameter.isFinite()) return BucketFormCode.ERR_BOTTOM_NOT_FINITE
        if (!input.height.isFinite()) return BucketFormCode.ERR_HEIGHT_NOT_FINITE
        if (input.topDiameter > BucketFormLimits.MAX_DIAMETER_CM ||
            input.bottomDiameter > BucketFormLimits.MAX_DIAMETER_CM ||
            input.height > BucketFormLimits.MAX_HEIGHT_CM
        ) return BucketFormCode.ERR_OVER_LIMIT
        if (input.topDiameter < BucketFormLimits.MIN_DIAMETER_CM ||
            input.bottomDiameter < BucketFormLimits.MIN_DIAMETER_CM ||
            input.height < BucketFormLimits.MIN_HEIGHT_CM
        ) return BucketFormCode.ERR_UNDER_LIMIT
        if (input.topDiameter < input.bottomDiameter) return BucketFormCode.ERR_INVERTED_TAPER
        return BucketFormCode.OK
    }

    /** 单位桶高容量：容量除以桶高，反映桶身纵向盛水密度；非法结果回退 0.0。 */
    fun capacityPerHeight(result: BucketFormResult, input: BucketFormInput): Double {
        if (result.errorCode != BucketFormCode.OK) {
            return 0.0
        }
        return safeDivide(result.capacityLiter, input.height)
    }

    /** 板条数是否为偶数：偶数板桶身左右对称，选板备料时可成对下料。 */
    fun staveCountEven(result: BucketFormResult): Boolean {
        return result.staveCount % 2 == 0
    }

    /** 有限性判定：NaN 与无穷均视为非法。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    /** 安全除法：分母非正回退 0.0，统计环节同样禁止除零。 */
    private fun safeDivide(numerator: Double, denominator: Double): Double {
        if (denominator.isNaN() || denominator.isInfinite() || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }
}

/** 几何复核报告字段集合；失败场景各量回退 0.0，不携带 null。 */
data class FormGeometryReport(
    val topCircumference: Double,
    val bottomCircumference: Double,
    val staveFaceArea: Double,
    val capacityPerStaveLiter: Double,
    val taperRatio: Double,
    val arcMargin: Double,
)

/** 批量形制汇总结果；totalCount 含失败项，validCount 只数成立项，两者差即拒收数。 */
data class BatchFormSummary(
    val totalCount: Int,
    val validCount: Int,
    val averageCapacityLiter: Double,
    val maxCapacityLiter: Double,
)
