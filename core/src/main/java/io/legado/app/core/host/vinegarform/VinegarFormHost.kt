package io.legado.app.core.host.vinegarform

/**
 * 酿缸形制宿主：输入缸容/投料量/曲比，输出料液比、发酵强度、预计出品率。
 * 为什么无状态：Host 不持计数器，计数交给 Stats；同一入参两次调用结果逐字相等，保证幂等。
 * 适用条件：纯 JVM 测算，不接 IO、不读系统钟；时间类口径由上层以 nowMs 入参传入。
 */
class VinegarFormHost {

    /**
     * 形制测算主入口。校验顺序写死为：非有限 → 缸容 → 投料 → 曲比 → 超装缸容。
     * 为什么先拦非有限：NaN 参与区间比较会全部落空，先拦截才能让后续错误码语义确定。
     */
    fun evaluate(spec: FormSpec): FormResult {
        if (!isFinite(spec.vatCapacity) || !isFinite(spec.feedKg) || !isFinite(spec.kojiRatio)) {
            return fallback(FormErrorCode.NON_FINITE, "存在 NaN 或无穷值，无法参与形制测算")
        }
        if (spec.vatCapacity < VAT_MIN || spec.vatCapacity > VAT_MAX) {
            return fallback(FormErrorCode.VAT_INVALID, "缸容越界，有效区间 [$VAT_MIN, $VAT_MAX] 升")
        }
        if (spec.feedKg < FEED_MIN || spec.feedKg > FEED_MAX) {
            return fallback(FormErrorCode.FEED_INVALID, "投料量越界，有效区间 [$FEED_MIN, $FEED_MAX] 千克")
        }
        if (spec.kojiRatio < RATIO_MIN || spec.kojiRatio > RATIO_MAX) {
            return fallback(FormErrorCode.RATIO_INVALID, "曲比越界，有效区间 [$RATIO_MIN, $RATIO_MAX]")
        }
        val feedVol = spec.feedKg / FEED_DENSITY
        if (feedVol > spec.vatCapacity) {
            return fallback(FormErrorCode.OVER_CAPACITY, "投料折算体积超过缸容，形制不成立")
        }
        return compute(spec, feedVol)
    }

    /**
     * 批量形制测算：逐条独立判错，单条坏值不波及整批。
     * 为什么逐条隔离：上层导入配方清单时，一条越界配方不应让整批结果落空；空清单返空列表。
     */
    fun evaluateBatch(specs: List<FormSpec>): List<FormResult> {
        if (specs.isEmpty()) {
            return emptyList()
        }
        return specs.map { evaluate(it) }
    }

    /** 有效入参下的三项测算：料液比、发酵强度、出品率。所有除法先判分母，禁除零。 */
    private fun compute(spec: FormSpec, feedVol: Double): FormResult {
        val liquidVol = spec.vatCapacity - feedVol
        val liquidSolidRatio = if (feedVol > 0.0) liquidVol / feedVol else 0.0
        val ratioPart = (spec.kojiRatio / RATIO_MAX).coerceIn(0.0, 1.0)
        val liquidPart = (liquidSolidRatio / REFERENCE_LIQUID_RATIO).coerceIn(0.0, 1.0)
        // 强度由曲比（酶系丰度）与料液比（溶氧传质）各占一半合成，再钳到单位区间。
        val intensity = (0.5 * ratioPart + 0.5 * liquidPart).coerceIn(0.0, 1.0)
        val fillRatio = if (spec.vatCapacity > 0.0) feedVol / spec.vatCapacity else 0.0
        val overfeedPenalty = if (fillRatio > OVERFEED_RATIO) OVERFEED_PENALTY else 0.0
        // 出品率以基础档为底，随强度上浮，装料过满扣减；上下限双钳制，避免负出品或超物理上限。
        val yieldRate = (BASE_YIELD + intensity * YIELD_INTENSITY_GAIN - overfeedPenalty)
            .coerceIn(0.0, YIELD_CAP)
        val ratioBand = ratioBandOf(spec.kojiRatio)
        val liquidBand = liquidBandOf(liquidSolidRatio)
        val warnings = buildWarnings(fillRatio, ratioBand, liquidBand)
        return FormResult(
            liquidSolidRatio = liquidSolidRatio,
            intensity = intensity,
            yieldRate = yieldRate,
            feedVol = feedVol,
            liquidVol = liquidVol,
            fillRatio = fillRatio,
            ratioBand = ratioBand,
            liquidBand = liquidBand,
            warnings = warnings,
            errorCode = FormErrorCode.OK,
            message = "形制测算完成"
        )
    }

    /** 曲比分档：薄/适中/厚两档分界写死，档位只提示风险，不改变错误判码。 */
    private fun ratioBandOf(ratio: Double): RatioBand {
        return when {
            ratio < RATIO_LOW_EDGE -> RatioBand.LOW
            ratio < RATIO_HIGH_EDGE -> RatioBand.BALANCED
            else -> RatioBand.HIGH
        }
    }

    /** 料液比分档：比值越小料越浓，越大料越稀；零投料时比值归零，按偏浓档提示。 */
    private fun liquidBandOf(ratio: Double): LiquidBand {
        return when {
            ratio < LIQUID_THICK_EDGE -> LiquidBand.THICK
            ratio < LIQUID_THIN_EDGE -> LiquidBand.MODERATE
            else -> LiquidBand.THIN
        }
    }

    /** 风险提示清单：装料过满、曲比偏厚、料浓/料稀各一条；无风险时返空表。 */
    private fun buildWarnings(
        fillRatio: Double,
        ratioBand: RatioBand,
        liquidBand: LiquidBand
    ): List<String> {
        val warnings = mutableListOf<String>()
        if (fillRatio > OVERFEED_RATIO) {
            warnings.add("装料过满，顶隙不足，排热传质受限")
        }
        if (ratioBand == RatioBand.HIGH) {
            warnings.add("曲比偏高，注意酶系过旺抑制主酵")
        }
        if (liquidBand == LiquidBand.THICK) {
            warnings.add("料液比偏小，传质与溶氧受限")
        }
        if (liquidBand == LiquidBand.THIN) {
            warnings.add("料液比偏大，浸出过度稀释风味")
        }
        return warnings
    }

    /**
     * 适配度判定：以装料占比为主轴，配合错误码给四档适配结论。
     * 为什么偏满/偏空分开提示：偏满伤排热，偏空伤缸温稳定，工艺对策不同，不能合并成一档。
     */
    fun fitOf(result: FormResult): FormFit {
        if (result.errorCode != FormErrorCode.OK) {
            return FormFit.UNFIT
        }
        return when {
            result.fillRatio > OVERFEED_RATIO -> FormFit.TIGHT
            result.fillRatio < LOOSE_RATIO -> FormFit.LOOSE
            else -> FormFit.SUITABLE
        }
    }

    /**
     * 批量汇总：复用逐条测算结果，按错误码分桶并摊平均出品率。
     * 为什么汇总不再单独算一遍：保证汇总口径与单条结果逐字一致，避免两套算法漂移。
     */
    fun summarize(specs: List<FormSpec>): FormBatchSummary {
        val results = evaluateBatch(specs)
        val total = results.size
        val ok = results.count { it.errorCode == FormErrorCode.OK }
        val overCapacity = results.count { it.errorCode == FormErrorCode.OVER_CAPACITY }
        val invalid = total - ok
        val avgYield = if (total == 0) 0.0 else results.sumOf { it.yieldRate } / total
        return FormBatchSummary(
            total = total,
            ok = ok,
            invalid = invalid,
            overCapacity = overCapacity,
            avgYield = avgYield
        )
    }

    /** 风险提示条数：供上层角标直接取用，不必再展开 warnings 表判空。 */
    fun warningCount(result: FormResult): Int {
        return result.warnings.size
    }

    /** 是否落在适配区间：适配度为 SUITABLE 即形制成立且装料适中，供清单筛选用。 */
    fun isSuitable(result: FormResult): Boolean {
        return fitOf(result) == FormFit.SUITABLE
    }

    /** 出错兜底：三项指标给零值，错误码与说明随结果返回，绝不抛异常、绝不返 null。 */
    private fun fallback(code: FormErrorCode, message: String): FormResult {
        return FormResult(
            liquidSolidRatio = 0.0,
            intensity = 0.0,
            yieldRate = 0.0,
            feedVol = 0.0,
            liquidVol = 0.0,
            fillRatio = 0.0,
            ratioBand = RatioBand.LOW,
            liquidBand = LiquidBand.THICK,
            warnings = emptyList(),
            errorCode = code,
            message = message
        )
    }

    /** 有限值判定：NaN 与正负无穷都视为非有限，交由上游错误码处理。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    companion object {
        /** 缸容下限（升）：小于 1 升不构成可测算的酿缸形制。 */
        const val VAT_MIN: Double = 1.0
        /** 缸容上限（升）：超出按超大型窖池另案，本包口径不承接。 */
        const val VAT_MAX: Double = 100000.0
        /** 投料量下限（千克）：负值在发酵工艺上无意义，零投料交兜底包口径。 */
        const val FEED_MIN: Double = 0.0
        /** 投料量上限（千克）：与缸容上限配套的投料天花板。 */
        const val FEED_MAX: Double = 10000.0
        /** 曲比下限：曲重不得为负。 */
        const val RATIO_MIN: Double = 0.0
        /** 曲比上限：曲比过高会抑制主酵，半粮半曲已属极端配方。 */
        const val RATIO_MAX: Double = 0.5
        /** 粮料堆密度（千克/升）：把投料千克折算成缸内占用体积的常数。 */
        const val FEED_DENSITY: Double = 0.85
        /** 料液比参考档：三倍液料比为传质适中线，用于把料液比归一到强度分量。 */
        const val REFERENCE_LIQUID_RATIO: Double = 3.0
        /** 基础出品率：工艺顺利时的出品率打底值。 */
        const val BASE_YIELD: Double = 0.55
        /** 强度对出品率的上浮幅度：强度满格时在此基础上的最大增益。 */
        const val YIELD_INTENSITY_GAIN: Double = 0.35
        /** 出品率上限：成品占投料比的物理天花板。 */
        const val YIELD_CAP: Double = 0.95
        /** 装料占比红线：投料折算体积超过缸容七成视为装料过满。 */
        const val OVERFEED_RATIO: Double = 0.7
        /** 装料过满的出品率扣减：顶隙不足导致排热传质变差。 */
        const val OVERFEED_PENALTY: Double = 0.10
        /** 曲比薄/适中分界：低于 0.15 酶系偏薄，糖化启动偏慢。 */
        const val RATIO_LOW_EDGE: Double = 0.15
        /** 曲比适中/偏厚分界：高于 0.35 曲香过重，需防抑制主酵。 */
        const val RATIO_HIGH_EDGE: Double = 0.35
        /** 料液比偏浓分界：低于 2 倍液料比传质偏紧。 */
        const val LIQUID_THICK_EDGE: Double = 2.0
        /** 料液比偏稀分界：高于 4 倍液料比浸出偏过度。 */
        const val LIQUID_THIN_EDGE: Double = 4.0
        /** 装料偏空分界：投料占比低于两成视为缸内余量过大，缸温不易稳住。 */
        const val LOOSE_RATIO: Double = 0.2
    }
}
