package io.legado.app.core.host.bellowsstep

/**
 * 锻打力度五阶：从轻敲到大锤，对应不同工序力度。
 * 为什么用枚举而不是字符串：阶名是受控词表，枚举让漏写阶名在编译期暴露，上层切文案也只认枚举。
 */
enum class StepTier(val label: String) {
    /** 轻敲：整理表面、找正形状，力度最轻。 */
    TAP("轻敲"),

    /** 整型：小幅修正轮廓，力度略高于轻敲。 */
    SHAPE("整型"),

    /** 定型：把大致形状定下来，中等力度。 */
    SET("定型"),

    /** 锻合：把叠料焊到一起，力度较重。 */
    WELD("锻合"),

    /** 大锤：延展锻粗、成型，力度最重。 */
    SLEDGE("大锤")
}

/**
 * 入参错误码：力度 NaN 与负值分档返回，Host 不抛异常。
 */
enum class StepErrorCode {
    /** 力度合法，阶位判定成立。 */
    OK,

    /** 力度为 NaN：无法比较大小，不能落阶。 */
    FORCE_NAN,

    /** 力度为负：锻打力度不存在负值，按非法输入处理。 */
    FORCE_NEGATIVE
}

/**
 * 阶位判定回执。
 * 不可变 data class：判定完成后字段不再改动；非法路径阶位回退 [StepTier.TAP] 占位，错误码标明原因，永不为 null。
 */
data class StepResult(
    /** 落定的阶位；非法输入时回退 TAP 占位，以上层错误码为准。 */
    val tier: StepTier,

    /** 本次判定的力度原值。 */
    val force: Double,

    /** 阶区间下界（含）：下闭上开，下界值归属本阶。 */
    val lowerBound: Double,

    /** 阶区间上界（不含）：上界值归属高一阶；大锤阶上界为正无穷。 */
    val upperBound: Double,

    /** 是否恰好压在阶边界上：用于提示“再加重一档就换工序”。 */
    val boundaryHit: Boolean,

    /** 距下界的余量：force − lowerBound；非法回执为 0.0。 */
    val distanceToLower: Double,

    /** 距上界的余量：upperBound − force；大锤阶为正无穷，非法回执为 0.0。 */
    val distanceToUpper: Double,

    /** 错误码：OK 表示合法。 */
    val errorCode: StepErrorCode,

    /** 中文提示：落阶结论或回退原因。 */
    val message: String
)

/**
 * 五阶边界常数：四条分界线把力度轴切成五段。
 * 为什么成组存放：阶边界是一套联动口径，调一条就要复核相邻两段，拆成顶层常量容易漏改。
 */
data class StepBoundaries(
    /** 轻敲 / 整型分界：恰好 10.0 归整型（下界含）。 */
    val tapCeil: Double,

    /** 整型 / 定型分界：恰好 30.0 归定型。 */
    val shapeCeil: Double,

    /** 定型 / 锻合分界：恰好 60.0 归锻合。 */
    val setCeil: Double,

    /** 锻合 / 大锤分界：恰好 100.0 归大锤。 */
    val weldCeil: Double
) {
    companion object {
        /** 默认五阶边界：轻敲 [0,10)、整型 [10,30)、定型 [30,60)、锻合 [60,100)、大锤 [100,∞)。 */
        val DEFAULT: StepBoundaries = StepBoundaries(
            tapCeil = 10.0,
            shapeCeil = 30.0,
            setCeil = 60.0,
            weldCeil = 100.0
        )
    }

    /** 四条边界值清单：供“是否恰好压界”逐一比对。 */
    fun thresholds(): List<Double> = listOf(tapCeil, shapeCeil, setCeil, weldCeil)
}

/**
 * 阶位区间描述：把某一阶的下界、上界和成组带出，便于上层画力度刻度。
 * 上界不含：区间口径为 `[lower, upper)`，大锤阶上界为正无穷。
 */
data class StepInterval(
    val tier: StepTier,
    val lower: Double,
    val upper: Double
) {
    /** 区间宽度：大锤阶无上界，宽度记为正无穷；其余阶为上界减下界。 */
    val width: Double
        get() = if (upper.isInfinite()) Double.POSITIVE_INFINITY else upper - lower

    /** 区间中点：大锤阶无上界，中点回退下界，避免除出无意义的值。 */
    val midpoint: Double
        get() = if (upper.isInfinite()) lower else (lower + upper) / 2.0
}
