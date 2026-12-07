package io.legado.app.core.host.sachetform

/**
 * 香囊形制纯计算模型：囊长、囊宽、布料孔隙率、香料重 → 透气面积、填充容积、留香时长。
 *
 * 为什么越界只落错误码：本层是只读工艺注记，不能因一条坏数据中断整批清点；
 * 故非法入参在模型内收口为确定结论，不抛异常、不除零。
 * 适用条件：长宽单位毫米，孔隙率为 0–1 比例，香料重单位克；纯 JVM，无平台依赖。
 */

/** 形制归因枚举：READY 形制成立；LENGTH_INVALID 囊长越界；WIDTH_INVALID 囊宽越界；
 *  POROSITY_INVALID 孔隙率越界；WEIGHT_INVALID 香料重越界；NAN_INPUT 含非数值；
 *  ZERO_AREA 有效透气面积为零；INVALID 兜底非法。 */
enum class SachetformReason {
    READY,
    LENGTH_INVALID,
    WIDTH_INVALID,
    POROSITY_INVALID,
    WEIGHT_INVALID,
    NAN_INPUT,
    ZERO_AREA,
    INVALID,
}

/** 形制输入边界与当量常数：尺寸 10–500 毫米；香料 0.1–500 克；孔隙率 0–1。 */
object SachetformBounds {
    /** 囊形最小边长（毫米）：小于此值裁不出可缝合的囊袋。 */
    const val MIN_DIM_MM = 10.0
    /** 囊形最大边长（毫米）：超过此值布料承重与束口均不可控。 */
    const val MAX_DIM_MM = 500.0
    /** 香料最小称重（克）：低于此值称不准，形不成有效香包。 */
    const val MIN_WEIGHT_G = 0.1
    /** 香料最大装填（克）：超过此值囊体鼓胀、缝线承压。 */
    const val MAX_WEIGHT_G = 500.0
    /** 孔隙率下限：0 为完全不透气。 */
    const val MIN_POROSITY = 0.0
    /** 孔隙率上限：1 为完全通透，布料已等同于网眼。 */
    const val MAX_POROSITY = 1.0
    /** 当量填香厚度（毫米）：派单未给厚度，按常见平缝香囊当量 6 毫米折算容积。 */
    const val PACK_DEPTH_MM = 6.0
    /** 留香基准重量：10 克香粉对应基准留香时长，重量因子以此为分母。 */
    const val REF_WEIGHT_G = 10.0
    /** 基准留香时长（小时）：参照 10 克、孔隙率 0.5 的普通棉囊。 */
    const val BASE_HOURS = 72.0
}

/**
 * 形制结论（不可变；数值字段均有确定默认值，禁止 null 兜底）。
 *
 * @property reason 归因码；@property resolved 形制是否成立可落囊；
 * @property messageKey 提示文案键；@property adviceKey 处置建议键；
 * @property breathAreaMm2 双面透气面积；@property fillVolumeMm3 填充容积；
 * @property durationHours 推算留香时长；@property aspectRatio 长宽比；
 * @property areaPerGramMm2 每克香承担的透气面积；@property fullnessRatio 装填饱满度 proxy。
 */
data class SachetformResult(
    val reason: SachetformReason = SachetformReason.INVALID,
    val resolved: Boolean = false,
    val messageKey: String = "",
    val adviceKey: String = "",
    val lengthMm: Double = 0.0,
    val widthMm: Double = 0.0,
    val porosity: Double = 0.0,
    val spiceWeightG: Double = 0.0,
    val breathAreaMm2: Double = 0.0,
    val fillVolumeMm3: Double = 0.0,
    val durationHours: Double = 0.0,
    val aspectRatio: Double = 0.0,
    val areaPerGramMm2: Double = 0.0,
    val fullnessRatio: Double = 0.0,
)

/** 纯计算模型：无状态、不读系统钟、不做 IO，便于逐条对照单测。 */
object SachetformModel {

    /** 先判非数值：NaN 与任何区间比较恒假，必须最先收口，避免漏进后续判定。 */
    fun hasNaN(lengthMm: Double, widthMm: Double, porosity: Double, spiceWeightG: Double): Boolean =
        lengthMm.isNaN() || widthMm.isNaN() || porosity.isNaN() || spiceWeightG.isNaN()

    /** 透气面积 = 正反两片料面积之和 × 孔隙率；孔隙率折算可透气比例，故乘在面积外侧。 */
    fun breathArea(lengthMm: Double, widthMm: Double, porosity: Double): Double =
        2.0 * lengthMm * widthMm * porosity

    /** 填充容积 = 面幅 × 当量厚度；厚度取常数当量，不引入未给定的立体尺寸。 */
    fun fillVolume(lengthMm: Double, widthMm: Double): Double =
        lengthMm * widthMm * SachetformBounds.PACK_DEPTH_MM

    /** 留香时长随香料重与透气度同向增长；除法前先判基准重量非零（常数再补一道双保险）。 */
    fun durationHours(spiceWeightG: Double, porosity: Double): Double {
        if (SachetformBounds.REF_WEIGHT_G <= 0.0) return 0.0
        val weightFactor = spiceWeightG / SachetformBounds.REF_WEIGHT_G
        val breathFactor = 0.5 + porosity
        return SachetformBounds.BASE_HOURS * weightFactor * breathFactor
    }

    /** 长宽比 = 长 / 宽；宽已在判定前确认为正，分母安全，比值仅作囊形扁圆参考。 */
    fun aspectRatio(lengthMm: Double, widthMm: Double): Double {
        if (widthMm <= 0.0) return 0.0
        return lengthMm / widthMm
    }

    /** 每克香承担透气面积 = 透气面积 / 香料重；重量已确认为正，分母安全。 */
    fun areaPerGram(breathAreaMm2: Double, spiceWeightG: Double): Double {
        if (spiceWeightG <= 0.0) return 0.0
        return breathAreaMm2 / spiceWeightG
    }

    /** 饱满度 proxy = 香料重 / 填充容积；容积已确认非正先兜底 0，只作相对松紧参考。 */
    fun fullness(weightG: Double, volumeMm3: Double): Double {
        if (volumeMm3 <= 0.0) return 0.0
        return weightG / volumeMm3
    }

    /** 孔隙率文案档：0 闭气、(0,0.35) 偏密、[0.35,0.75) 适中、[0.75,1] 通透，供壳层取提示。 */
    fun porosityLabel(porosity: Double): String = when {
        porosity <= 0.0 -> "sachet.porosity.airless"
        porosity < 0.35 -> "sachet.porosity.tight"
        porosity < 0.75 -> "sachet.porosity.moderate"
        else -> "sachet.porosity.open"
    }

    /** 重量文案档：低于下限偏轻、区间内适中、超上限偏重，边界归属与主判定保持一致。 */
    fun weightLabel(weightG: Double): String = when {
        weightG < SachetformBounds.MIN_WEIGHT_G -> "sachet.weight.light"
        weightG > SachetformBounds.MAX_WEIGHT_G -> "sachet.weight.heavy"
        else -> "sachet.weight.moderate"
    }

    /** 主判定：按 NaN → 长 → 宽 → 孔隙率 → 重量 → 面积 的顺序收口，首个非法即定码。 */
    fun compute(
        lengthMm: Double,
        widthMm: Double,
        porosity: Double,
        spiceWeightG: Double,
    ): SachetformResult {
        if (hasNaN(lengthMm, widthMm, porosity, spiceWeightG)) {
            return SachetformResult(
                reason = SachetformReason.NAN_INPUT,
                messageKey = "sachet.form.nan",
                adviceKey = "sachet.form.advice.nan",
            )
        }
        if (lengthMm < SachetformBounds.MIN_DIM_MM || lengthMm > SachetformBounds.MAX_DIM_MM) {
            return SachetformResult(
                reason = SachetformReason.LENGTH_INVALID,
                lengthMm = lengthMm,
                widthMm = widthMm,
                porosity = porosity,
                spiceWeightG = spiceWeightG,
                messageKey = "sachet.form.length.invalid",
                adviceKey = "sachet.form.advice.length",
            )
        }
        if (widthMm < SachetformBounds.MIN_DIM_MM || widthMm > SachetformBounds.MAX_DIM_MM) {
            return SachetformResult(
                reason = SachetformReason.WIDTH_INVALID,
                lengthMm = lengthMm,
                widthMm = widthMm,
                porosity = porosity,
                spiceWeightG = spiceWeightG,
                messageKey = "sachet.form.width.invalid",
                adviceKey = "sachet.form.advice.width",
            )
        }
        if (porosity < SachetformBounds.MIN_POROSITY || porosity > SachetformBounds.MAX_POROSITY) {
            return SachetformResult(
                reason = SachetformReason.POROSITY_INVALID,
                lengthMm = lengthMm,
                widthMm = widthMm,
                porosity = porosity,
                spiceWeightG = spiceWeightG,
                messageKey = "sachet.form.porosity.invalid",
                adviceKey = "sachet.form.advice.porosity",
            )
        }
        if (spiceWeightG < SachetformBounds.MIN_WEIGHT_G || spiceWeightG > SachetformBounds.MAX_WEIGHT_G) {
            return SachetformResult(
                reason = SachetformReason.WEIGHT_INVALID,
                lengthMm = lengthMm,
                widthMm = widthMm,
                porosity = porosity,
                spiceWeightG = spiceWeightG,
                messageKey = "sachet.form.weight.invalid",
                adviceKey = "sachet.form.advice.weight",
            )
        }
        val area = breathArea(lengthMm, widthMm, porosity)
        if (area <= 0.0) {
            return SachetformResult(
                reason = SachetformReason.ZERO_AREA,
                lengthMm = lengthMm,
                widthMm = widthMm,
                porosity = porosity,
                spiceWeightG = spiceWeightG,
                messageKey = "sachet.form.area.zero",
                adviceKey = "sachet.form.advice.area",
            )
        }
        val volume = fillVolume(lengthMm, widthMm)
        val hours = durationHours(spiceWeightG, porosity)
        return SachetformResult(
            reason = SachetformReason.READY,
            resolved = true,
            messageKey = "sachet.form.ready",
            adviceKey = "sachet.form.advice.ready",
            lengthMm = lengthMm,
            widthMm = widthMm,
            porosity = porosity,
            spiceWeightG = spiceWeightG,
            breathAreaMm2 = area,
            fillVolumeMm3 = volume,
            durationHours = hours,
            aspectRatio = aspectRatio(lengthMm, widthMm),
            areaPerGramMm2 = areaPerGram(area, spiceWeightG),
            fullnessRatio = fullness(spiceWeightG, volume),
        )
    }

    /** 把成立结论的派生指标摊成只读映射，供 Host 汇总；非法结论各项回 0，不抛异常。 */
    fun describe(result: SachetformResult): Map<String, Double> = mapOf(
        "breathAreaMm2" to result.breathAreaMm2,
        "fillVolumeMm3" to result.fillVolumeMm3,
        "durationHours" to result.durationHours,
        "aspectRatio" to result.aspectRatio,
        "areaPerGramMm2" to result.areaPerGramMm2,
        "fullnessRatio" to result.fullnessRatio,
    )
}
