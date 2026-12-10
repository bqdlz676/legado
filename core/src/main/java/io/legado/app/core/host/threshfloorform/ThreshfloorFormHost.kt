package io.legado.app.core.host.threshfloorform

/**
 * 场圃摊晒阶 Host：把 YardInput 折算成干燥速率、可摊谷量与损失率。
 * 设计原则：越界与缺失只记错误码并截断到安全区间，绝不抛异常，保证上层榜单可遍历。
 */
class ThreshfloorFormHost {

    /** 非有限值兜底：NaN/Inf 无法参与比较，先按 0 替换并提示调用方错误位已置。 */
    private fun finiteOrZero(v: Double): Double {
        return if (v.isNaN() || v.isInfinite()) 0.0 else v
    }

    /** 单边截断：低于下限按下限，高于上限按上限；适用所有连续入参的安全口径。 */
    private fun clamp(v: Double, min: Double, max: Double): Double {
        val safe = finiteOrZero(v)
        return when {
            safe < min -> min
            safe > max -> max
            else -> safe
        }
    }

    /** 错误码判定：面积、厚度、风速逐位校验，NaN 单独置位；返回位掩码与说明串。 */
    private fun inspect(input: YardInput): Pair<Int, MutableList<String>> {
        var code = 0
        val reasons = mutableListOf<String>()
        if (input.areaM2.isNaN() || input.areaM2.isInfinite()) {
            code = code or FormError.ERR_AREA or FormError.ERR_NAN
            reasons.add("面积为非数值")
        } else if (input.areaM2 <= 0.0 || input.areaM2 > YardLimits.AREA_MAX_M2) {
            code = code or FormError.ERR_AREA
            reasons.add("面积越界")
        }
        if (input.thicknessMm.isNaN() || input.thicknessMm.isInfinite()) {
            code = code or FormError.ERR_THICK or FormError.ERR_NAN
            reasons.add("厚度为非数值")
        } else if (input.thicknessMm < 0.0 || input.thicknessMm > YardLimits.THICK_MAX_MM) {
            code = code or FormError.ERR_THICK
            reasons.add("厚度越界")
        }
        if (input.windMs.isNaN() || input.windMs.isInfinite()) {
            code = code or FormError.ERR_WIND or FormError.ERR_NAN
            reasons.add("风速为非数值")
        } else if (input.windMs < 0.0 || input.windMs > YardLimits.WIND_MAX_MS) {
            code = code or FormError.ERR_WIND
            reasons.add("风速越界")
        }
        return code to reasons
    }

    /**
     * 干燥速率：基准速率随风速增益、随厚度反比折减。
     * 为什么这么算：摊晒干燥由表层通风驱动，风越大带走水汽越快；铺层越厚内部越难散水，
     * 所以厚度取反比。风速低于参考风速时增益封顶为 1，避免微风也被放大。
     * 适用条件：谷物常规含水率区间、露天场院；雨天与高湿环境不在本模型口径内。
     */
    fun dryingRate(areaM2: Double, thicknessMm: Double, windMs: Double): Double {
        val thick = clamp(thicknessMm, 0.0, YardLimits.THICK_MAX_MM)
        val wind = clamp(windMs, 0.0, YardLimits.WIND_MAX_MS)
        val windFactor = 1.0 + (wind / YardLimits.REF_WIND_MS).coerceAtMost(1.0) * YardLimits.WIND_GAIN_FACTOR
        val thickFactor = (YardLimits.REF_THICKNESS_MM / thick.coerceAtLeast(1.0)).coerceIn(YardLimits.THICK_FACTOR_MIN, YardLimits.THICK_FACTOR_MAX)
        val raw = YardLimits.BASE_RATE_PER_HOUR * windFactor * thickFactor
        return raw.coerceAtLeast(0.0)
    }

    /**
     * 可摊谷量：铺层体积乘容重折吨。
     * 为什么这么算：厚度毫米先换米再乘面积立方米，容重取 780 千克每立方米的通用谷值，
     * 最后除以 1000 得吨。面积或厚度为 0 时体积为 0，结果自然为 0。
     * 适用条件：散粒谷实铺，不含装袋堆垛；容重偏差由外部按粮种再校。
     */
    fun spreadableTon(areaM2: Double, thicknessMm: Double): Double {
        val area = clamp(areaM2, 0.0, YardLimits.AREA_MAX_M2)
        val thick = clamp(thicknessMm, 0.0, YardLimits.THICK_MAX_MM)
        val volumeM3 = area * (thick / YardLimits.MM_PER_M)
        val massKg = volumeM3 * YardLimits.BULK_DENSITY_KG_PER_M3
        return (massKg / YardLimits.KG_PER_TON).coerceAtLeast(0.0)
    }

    /**
     * 损失率：扬尘损失加闷籽损失两段相加。
     * 为什么这么算：超过起风线后风速每高一米每秒带走表层细粒，按线性增量累计；
     * 超过闷籽线后厚度越大内层发热变质越多，同样线性累计。两段互不重叠，便于分解复盘。
     * 适用条件：露天摊晒；仓储霉变、鼠雀损耗不在本模型口径内。
     */
    fun lossRate(windMs: Double, thicknessMm: Double): Double {
        val wind = clamp(windMs, 0.0, YardLimits.WIND_MAX_MS)
        val thick = clamp(thicknessMm, 0.0, YardLimits.THICK_MAX_MM)
        val windDust = if (wind > YardLimits.WIND_DUST_MS) {
            (wind - YardLimits.WIND_DUST_MS) * YardLimits.WIND_DUST_FACTOR
        } else {
            0.0
        }
        val thickMusty = if (thick > YardLimits.THICK_MUSTY_MM) {
            (thick - YardLimits.THICK_MUSTY_MM) * YardLimits.THICK_MUSTY_FACTOR
        } else {
            0.0
        }
        return (windDust + thickMusty).coerceIn(0.0, YardLimits.LOSS_PCT_MAX)
    }

    /** 主入口：校验位掩码 + 截断入参 + 三段折算；错误码非 0 时结果仍为确定对象。 */
    fun compute(input: YardInput): YardResult {
        val (code, reasons) = inspect(input)
        val rate = dryingRate(input.areaM2, input.thicknessMm, input.windMs)
        val ton = spreadableTon(input.areaM2, input.thicknessMm)
        val loss = lossRate(input.windMs, input.thicknessMm)
        val reason = if (reasons.isEmpty()) "正常" else reasons.joinToString("；")
        return YardResult(
            dryingRatePerHour = rate,
            spreadableGrainTon = ton,
            lossRatePct = loss,
            errorCode = code,
            reason = reason
        )
    }

    /** 批量入口：逐条独立折算，单条异常不会中断整批；本实现纯函数，重复调用结果一致。 */
    fun computeAll(inputs: List<YardInput>): List<YardResult> {
        return inputs.map { compute(it) }
    }

    /** 错误位查询：供 Stats 与外层把有效条目和兜底条目分开统计。 */
    fun hasError(code: Int, mask: Int): Boolean {
        return (code and mask) != 0
    }

    /** 逐字段状态：面积、厚度、风速分别给出合法标记与截断值；字段名固定便于报表对齐。 */
    fun fieldStates(input: YardInput): List<FieldState> {
        val areaValid = !input.areaM2.isNaN() && !input.areaM2.isInfinite() &&
            input.areaM2 >= 0.0 && input.areaM2 <= YardLimits.AREA_MAX_M2
        val thickValid = !input.thicknessMm.isNaN() && !input.thicknessMm.isInfinite() &&
            input.thicknessMm >= 0.0 && input.thicknessMm <= YardLimits.THICK_MAX_MM
        val windValid = !input.windMs.isNaN() && !input.windMs.isInfinite() &&
            input.windMs >= 0.0 && input.windMs <= YardLimits.WIND_MAX_MS
        return listOf(
            FieldState("area", areaValid, input.areaM2, clamp(input.areaM2, 0.0, YardLimits.AREA_MAX_M2)),
            FieldState("thickness", thickValid, input.thicknessMm, clamp(input.thicknessMm, 0.0, YardLimits.THICK_MAX_MM)),
            FieldState("wind", windValid, input.windMs, clamp(input.windMs, 0.0, YardLimits.WIND_MAX_MS))
        )
    }

    /** 诊断打包：折算结果与字段状态一次返回，外层无需重复调用校验逻辑。 */
    fun diagnose(input: YardInput): FormDiagnostics {
        return FormDiagnostics(input = input, result = compute(input), fields = fieldStates(input))
    }

    /**
     * 干燥时长估算：含水率差除以每小时下降百分点得所需小时数。
     * 为什么用线性外推：薄摊阶段含水率与时间近似线性，厚摊闷籽场景已在损失率中另计；
     * 适用条件：当前含水率高于目标值，低于目标时时长记 0。
     */
    fun estimateDryHours(input: YardInput, currentMoisturePct: Double): DryEstimate {
        val rate = dryingRate(input.areaM2, input.thicknessMm, input.windMs)
        val gap = (currentMoisturePct - DryTargets.TARGET_MOISTURE_PCT).coerceAtLeast(0.0)
        val hours = if (rate <= 0.0) DryTargets.MAX_DRY_HOURS.toDouble() else gap / rate
        val feasible = hours <= DryTargets.MAX_DRY_HOURS
        return DryEstimate(hoursNeeded = hours, feasible = feasible)
    }

    /** 批次对照：损失率低者优先，损失相同时可摊量大者优先；返回 -1/0/1 供排序使用。 */
    fun compareBatches(a: YardResult, b: YardResult): Int {
        val byLoss = a.lossRatePct.compareTo(b.lossRatePct)
        if (byLoss != 0) return byLoss
        return b.spreadableGrainTon.compareTo(a.spreadableGrainTon)
    }

    /** 问题键列表：把位掩码翻译成可读字段键，供日志按字段聚合，不依赖中文说明串匹配。 */
    fun issueKeys(code: Int): List<String> {
        val keys = mutableListOf<String>()
        if (hasError(code, FormError.ERR_AREA)) keys.add("area")
        if (hasError(code, FormError.ERR_THICK)) keys.add("thickness")
        if (hasError(code, FormError.ERR_WIND)) keys.add("wind")
        if (hasError(code, FormError.ERR_NAN)) keys.add("nan")
        return keys
    }
}
