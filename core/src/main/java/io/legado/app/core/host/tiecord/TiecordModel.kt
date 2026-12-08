package io.legado.app.core.host.tiecord

/**
 * 系绳兜底纯计算模型：六种坏输入各收口为确定对象，禁止 null、禁止抛异常。
 *
 * 为什么兜底也要给确定值：壳层拿不到对象就会在渲染处二次崩；这里把坏参数钳到边界常数，
 * 让后续形制/分阶环节仍能拿到一套可运算的默认囊形。纯 JVM，无平台依赖。
 */

/** 兜底缺陷类别：EMPTY_SHAPE 空囊形；ZERO_POROSITY 零孔隙率；NEGATIVE_WEIGHT 负香料重；
 *  ALL_NAN 参数全 NaN；OVERSIZE 极巨超上限；UNDERSIZE 极微低于下限；NONE 无缺陷。 */
enum class BlankKind {
    EMPTY_SHAPE,
    ZERO_POROSITY,
    NEGATIVE_WEIGHT,
    ALL_NAN,
    OVERSIZE,
    UNDERSIZE,
    NONE,
}

/** 兜底归因：RECOVERED 输入虽偏但已钳回可用区间；FALLBACK 无法回推，直接落默认囊形。 */
enum class BlankReason {
    RECOVERED,
    FALLBACK,
}

/** 兜底边界常数：与形制包同一套工艺区间，避免两处默认值打架。 */
object TiecordBounds {
    const val MIN_DIM_MM = 10.0
    const val MAX_DIM_MM = 500.0
    const val MIN_WEIGHT_G = 0.1
    const val MAX_WEIGHT_G = 500.0
    const val MIN_POROSITY = 0.0
    const val MAX_POROSITY = 1.0
    /** 缺省囊长（毫米）：无可用尺寸时的兜底面幅。 */
    const val DEFAULT_LENGTH_MM = 100.0
    /** 缺省囊宽（毫米）。 */
    const val DEFAULT_WIDTH_MM = 60.0
    /** 缺省孔隙率：中等透气。 */
    const val DEFAULT_POROSITY = 0.5
    /** 缺省香料重（克）。 */
    const val DEFAULT_WEIGHT_G = 10.0
}

/**
 * 兜底结论（不可变；字段均有确定默认值，禁止 null）。
 *
 * @property kind 命中缺陷类别；@property reason 回退归因；@property recovered 是否回到可用区间；
 * @property fallbackLengthMm/fallbackWidthMm 钳后尺寸；@property fallbackPorosity 钳后孔隙率；
 * @property fallbackWeightG 钳后香料重；@property messageKey 提示文案键；
 * @property inputPreserved 可用原值是否被保留（仅钳坏值、未整体换默认囊形时为真）。
 */
data class TiecordBlankResult(
    val kind: BlankKind = BlankKind.NONE,
    val reason: BlankReason = BlankReason.FALLBACK,
    val recovered: Boolean = false,
    val fallbackLengthMm: Double = TiecordBounds.DEFAULT_LENGTH_MM,
    val fallbackWidthMm: Double = TiecordBounds.DEFAULT_WIDTH_MM,
    val fallbackPorosity: Double = TiecordBounds.DEFAULT_POROSITY,
    val fallbackWeightG: Double = TiecordBounds.DEFAULT_WEIGHT_G,
    val messageKey: String = "",
    val inputPreserved: Boolean = false,
) {

    /** 是否整体落默认囊形：FALLBACK 归因即未保留可用原值。 */
    fun isFallback(): Boolean = reason == BlankReason.FALLBACK

    /** 是否钳回可用区间：RECOVERED 归因即坏值已被夹回边界内。 */
    fun isRecovered(): Boolean = reason == BlankReason.RECOVERED
}

/** 纯计算模型：无状态、不读钟、不做 IO。 */
object TiecordModel {

    /** 四个入参全为 NaN 才记 ALL_NAN；单条 NaN 不归此类，避免口径混淆。 */
    fun allNaN(lengthMm: Double, widthMm: Double, porosity: Double, weightG: Double): Boolean =
        lengthMm.isNaN() && widthMm.isNaN() && porosity.isNaN() && weightG.isNaN()

    /** 钳到 [min, max]：非有限值先落默认值，再夹区间，杜绝 Inf/NaN 漏进下游。 */
    fun clamp(value: Double, min: Double, max: Double, default: Double): Double {
        if (value.isNaN() || value.isInfinite()) return default.coerceIn(min, max)
        return value.coerceIn(min, max)
    }

    /**
     * 缺陷识别与兜底收口。
     *
     * 判定顺序：全 NaN → 负香料重 → 空囊形 → 零孔隙率 → 极巨超限 → 极微低于下限。
     * 顺序即优先级：先收最不可能回推的坏值，再处理可钳回的越界；同类多条命中只记最先一条。
     */
    fun resolve(lengthMm: Double, widthMm: Double, porosity: Double, weightG: Double): TiecordBlankResult {
        if (allNaN(lengthMm, widthMm, porosity, weightG)) {
            return fallback(BlankKind.ALL_NAN, "tiecord.blank.allnan")
        }
        // 个别参数为 NaN/±Inf（其余合法）时，各大小比较均不命中，会把非有限值原样带进快照字段；
        // 这里前置剔出非有限，统一落默认囊形。全 NaN 口径仍由 [allNaN] 单独判定，保持不变。
        if (!lengthMm.isFinite() || !widthMm.isFinite() ||
            !porosity.isFinite() || !weightG.isFinite()
        ) {
            return fallback(BlankKind.ALL_NAN, "tiecord.blank.allnan")
        }
        if (weightG < 0.0) {
            return fallback(BlankKind.NEGATIVE_WEIGHT, "tiecord.blank.negative.weight")
        }
        if (lengthMm <= 0.0 || widthMm <= 0.0) {
            return fallback(BlankKind.EMPTY_SHAPE, "tiecord.blank.empty.shape")
        }
        if (porosity == 0.0) {
            return recoveredZeroPorosity(lengthMm, widthMm, weightG)
        }
        if (lengthMm > TiecordBounds.MAX_DIM_MM || widthMm > TiecordBounds.MAX_DIM_MM ||
            porosity > TiecordBounds.MAX_POROSITY || weightG > TiecordBounds.MAX_WEIGHT_G
        ) {
            return clampedOversize(lengthMm, widthMm, porosity, weightG)
        }
        if (lengthMm < TiecordBounds.MIN_DIM_MM || widthMm < TiecordBounds.MIN_DIM_MM ||
            weightG < TiecordBounds.MIN_WEIGHT_G
        ) {
            return clampedUndersize(lengthMm, widthMm, porosity, weightG)
        }
        return TiecordBlankResult(
            kind = BlankKind.NONE,
            reason = BlankReason.RECOVERED,
            recovered = true,
            fallbackLengthMm = lengthMm,
            fallbackWidthMm = widthMm,
            fallbackPorosity = porosity,
            fallbackWeightG = weightG,
            messageKey = "tiecord.blank.ok",
            inputPreserved = true,
        )
    }

    /** 全坏值直接落默认囊形：无法从输入回推，reason 记 FALLBACK，原值不保留。 */
    private fun fallback(kind: BlankKind, messageKey: String): TiecordBlankResult = TiecordBlankResult(
        kind = kind,
        reason = BlankReason.FALLBACK,
        recovered = false,
        inputPreserved = false,
        messageKey = messageKey,
    )

    /** 零孔隙率：尺寸与重量保留，孔隙率抬到默认中等透气，记已回收。 */
    private fun recoveredZeroPorosity(lengthMm: Double, widthMm: Double, weightG: Double): TiecordBlankResult =
        TiecordBlankResult(
            kind = BlankKind.ZERO_POROSITY,
            reason = BlankReason.RECOVERED,
            recovered = true,
            fallbackLengthMm = lengthMm,
            fallbackWidthMm = widthMm,
            fallbackPorosity = TiecordBounds.DEFAULT_POROSITY,
            fallbackWeightG = weightG,
            messageKey = "tiecord.blank.zero.porosity",
            inputPreserved = true,
        )

    /** 极巨：各值压到上限以内，尺寸重量仍可沿用钳后结果，记已回收。 */
    private fun clampedOversize(
        lengthMm: Double,
        widthMm: Double,
        porosity: Double,
        weightG: Double,
    ): TiecordBlankResult = TiecordBlankResult(
        kind = BlankKind.OVERSIZE,
        reason = BlankReason.RECOVERED,
        recovered = true,
        inputPreserved = true,
        fallbackLengthMm = clamp(lengthMm, TiecordBounds.MIN_DIM_MM, TiecordBounds.MAX_DIM_MM, TiecordBounds.DEFAULT_LENGTH_MM),
        fallbackWidthMm = clamp(widthMm, TiecordBounds.MIN_DIM_MM, TiecordBounds.MAX_DIM_MM, TiecordBounds.DEFAULT_WIDTH_MM),
        fallbackPorosity = clamp(porosity, TiecordBounds.MIN_POROSITY, TiecordBounds.MAX_POROSITY, TiecordBounds.DEFAULT_POROSITY),
        fallbackWeightG = clamp(weightG, TiecordBounds.MIN_WEIGHT_G, TiecordBounds.MAX_WEIGHT_G, TiecordBounds.DEFAULT_WEIGHT_G),
        messageKey = "tiecord.blank.oversize",
    )

    /** 极微：各值抬到下限以上，记已回收。 */
    private fun clampedUndersize(
        lengthMm: Double,
        widthMm: Double,
        porosity: Double,
        weightG: Double,
    ): TiecordBlankResult = TiecordBlankResult(
        kind = BlankKind.UNDERSIZE,
        reason = BlankReason.RECOVERED,
        recovered = true,
        inputPreserved = true,
        fallbackLengthMm = clamp(lengthMm, TiecordBounds.MIN_DIM_MM, TiecordBounds.MAX_DIM_MM, TiecordBounds.DEFAULT_LENGTH_MM),
        fallbackWidthMm = clamp(widthMm, TiecordBounds.MIN_DIM_MM, TiecordBounds.MAX_DIM_MM, TiecordBounds.DEFAULT_WIDTH_MM),
        fallbackPorosity = clamp(porosity, TiecordBounds.MIN_POROSITY, TiecordBounds.MAX_POROSITY, TiecordBounds.DEFAULT_POROSITY),
        fallbackWeightG = clamp(weightG, TiecordBounds.MIN_WEIGHT_G, TiecordBounds.MAX_WEIGHT_G, TiecordBounds.DEFAULT_WEIGHT_G),
        messageKey = "tiecord.blank.undersize",
    )

    /** 尺寸钳值：复用通用 clamp，缺省值取对应面幅，供 Host 与测试直接调用。 */
    fun clampDimension(value: Double, default: Double): Double =
        clamp(value, TiecordBounds.MIN_DIM_MM, TiecordBounds.MAX_DIM_MM, default)

    /** 重量钳值：夹在最小/最大装填之间，非有限值落默认克重。 */
    fun clampWeight(value: Double): Double =
        clamp(value, TiecordBounds.MIN_WEIGHT_G, TiecordBounds.MAX_WEIGHT_G, TiecordBounds.DEFAULT_WEIGHT_G)

    /** 孔隙率钳值：夹在 0–1 之间，非有限值落中等透气默认值。 */
    fun clampPorosity(value: Double): Double =
        clamp(value, TiecordBounds.MIN_POROSITY, TiecordBounds.MAX_POROSITY, TiecordBounds.DEFAULT_POROSITY)

    /** 单类缺陷样例：按类别返回一套确定兜底对象，供壳层预渲染六种空态。 */
    fun fallbackFor(kind: BlankKind): TiecordBlankResult = when (kind) {
        BlankKind.EMPTY_SHAPE -> fallback(kind, "tiecord.blank.empty.shape")
        BlankKind.ZERO_POROSITY -> recoveredZeroPorosity(
            TiecordBounds.DEFAULT_LENGTH_MM,
            TiecordBounds.DEFAULT_WIDTH_MM,
            TiecordBounds.DEFAULT_WEIGHT_G,
        )
        BlankKind.NEGATIVE_WEIGHT -> fallback(kind, "tiecord.blank.negative.weight")
        BlankKind.ALL_NAN -> fallback(kind, "tiecord.blank.allnan")
        BlankKind.OVERSIZE -> clampedOversize(
            TiecordBounds.MAX_DIM_MM + 1.0,
            TiecordBounds.DEFAULT_WIDTH_MM,
            TiecordBounds.DEFAULT_POROSITY,
            TiecordBounds.DEFAULT_WEIGHT_G,
        )
        BlankKind.UNDERSIZE -> clampedUndersize(
            TiecordBounds.MIN_DIM_MM - 1.0,
            TiecordBounds.DEFAULT_WIDTH_MM,
            TiecordBounds.DEFAULT_POROSITY,
            TiecordBounds.DEFAULT_WEIGHT_G,
        )
        BlankKind.NONE -> TiecordBlankResult(inputPreserved = true)
    }

    /** 兜底结论数值映射：钳后四项摊成只读映射，供壳层直接渲染默认囊形。 */
    fun describe(result: TiecordBlankResult): Map<String, Double> = mapOf(
        "fallbackLengthMm" to result.fallbackLengthMm,
        "fallbackWidthMm" to result.fallbackWidthMm,
        "fallbackPorosity" to result.fallbackPorosity,
        "fallbackWeightG" to result.fallbackWeightG,
    )

    /** 被保留的原值清单：按字段名列出，供壳层标明哪些输入未被默认值替换。 */
    fun preservedFields(result: TiecordBlankResult): List<String> {
        if (!result.inputPreserved) return emptyList()
        return listOf("lengthMm", "widthMm", "porosity", "weightG")
    }

    /** 缺陷类别文案键：按枚举取标签，供壳层在空态页标明命中哪类坏输入。 */
    fun kindLabel(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_SHAPE -> "tiecord.kind.empty.shape"
        BlankKind.ZERO_POROSITY -> "tiecord.kind.zero.porosity"
        BlankKind.NEGATIVE_WEIGHT -> "tiecord.kind.negative.weight"
        BlankKind.ALL_NAN -> "tiecord.kind.all.nan"
        BlankKind.OVERSIZE -> "tiecord.kind.oversize"
        BlankKind.UNDERSIZE -> "tiecord.kind.undersize"
        BlankKind.NONE -> "tiecord.kind.none"
    }

    /** 缺省囊形：一套全默认值的兜底结论，供壳层在无输入时先占位。 */
    fun defaultSash(): TiecordBlankResult = TiecordBlankResult(
        kind = BlankKind.NONE,
        reason = BlankReason.RECOVERED,
        recovered = true,
        inputPreserved = true,
        messageKey = "tiecord.blank.default",
    )
}
