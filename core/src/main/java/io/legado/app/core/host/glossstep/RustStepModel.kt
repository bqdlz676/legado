package io.legado.app.core.host.glossstep

/**
 * 锈蚀阶等级。
 * 为什么五级写死成枚举：镜样锈蚀是离散判级，等级序必须稳定可比对，
 * 索引 0..4 由轻到重，UNKNOWN 仅用于非法输入兜底，不参与排序统计。
 */
enum class StepLevel(val index: Int, val label: String) {
    NEW(0, "新"),
    MILD(1, "微"),
    SPOTTED(2, "斑"),
    HEAVY(3, "重"),
    ERODED(4, "蚀"),
    UNKNOWN(-1, "未定");

    /** 等级是否落在五级序列内：非法兜底等级不计入批次分布。 */
    fun isKnown(): Boolean = this != UNKNOWN

    /** 严重度权重：五级由轻到重取 0.2 递增到 1.0，供批次平均严重度计算。 */
    val severity: Double
        get() = when (this) {
            NEW -> 0.2
            MILD -> 0.4
            SPOTTED -> 0.6
            HEAVY -> 0.8
            ERODED -> 1.0
            UNKNOWN -> 0.0
        }

    /** 外观特征备注：给上层展示判级依据，与阶边界口径一致。 */
    val appearance: String
        get() = when (this) {
            NEW -> "表面光亮，无可见锈迹"
            MILD -> "边角略有失光，零星斑点"
            SPOTTED -> "斑驳成片，反射局部发暗"
            HEAVY -> "锈层连片，反射明显受损"
            ERODED -> "坑洼剥落，镜面基本失效"
            UNKNOWN -> "信息不足，无法描述外观"
        }
}

/** 判级错误码：越界与非法一律编码返回，不抛异常。 */
enum class StepCode(val code: Int, val reason: String) {
    OK(0, "落阶成功"),
    NAN_INPUT(1, "锈蚀分数为 NaN，无法比较边界"),
    NEGATIVE(2, "分数小于 0，不在锈蚀量域内"),
    OVERFLOW(3, "分数大于 1，超出归一化上界");

    fun isAcceptable(): Boolean = this == OK
}

/**
 * 锈蚀判级结果模型。
 * 为什么把所属区间上下界一并带回：等值归属必须可回源，
 * 调用方读 lowerBound/upperBound 即可复核该分数为何落此阶，不必翻代码。
 */
data class RustStepModel(
    val degree: Double,
    val level: StepLevel,
    val levelIndex: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val boundaryNote: String,
    val code: StepCode
) {
    val isValid: Boolean
        get() = code.isAcceptable() && level.isKnown()
}

/** 阶边界常量：五级分界值集中在此，Host 判定与测试断言共用同一组阈值。 */
object RustStepBounds {
    /** 分数归一化下界：锈蚀量最小为 0。 */
    const val MIN_DEGREE: Double = 0.0
    /** 分数归一化上界：锈蚀量最大为 1。 */
    const val MAX_DEGREE: Double = 1.0
    /** 新/微分界：0.15，归属下界（等于 0.15 落“微”）。 */
    const val B_NEW: Double = 0.15
    /** 微/斑分界：0.35，归属下界。 */
    const val B_MILD: Double = 0.35
    /** 斑/重分界：0.60，归属下界。 */
    const val B_SPOTTED: Double = 0.60
    /** 重/蚀分界：0.85，归属下界。 */
    const val B_HEAVY: Double = 0.85

    /** 各阶区间描述：写死下界含、上界不含，蚀阶上界含 1.0。 */
    fun intervalOf(level: StepLevel): Pair<Double, Double> {
        return when (level) {
            StepLevel.NEW -> Pair(MIN_DEGREE, B_NEW)
            StepLevel.MILD -> Pair(B_NEW, B_MILD)
            StepLevel.SPOTTED -> Pair(B_MILD, B_SPOTTED)
            StepLevel.HEAVY -> Pair(B_SPOTTED, B_HEAVY)
            StepLevel.ERODED -> Pair(B_HEAVY, MAX_DEGREE)
            StepLevel.UNKNOWN -> Pair(Double.NaN, Double.NaN)
        }
    }

    /** 区间备注：明确等值归属口径，避免“边界算哪阶”的歧义。 */
    fun noteOf(level: StepLevel): String {
        return when (level) {
            StepLevel.NEW -> "新：[0.00, 0.15)，下界含、上界不含"
            StepLevel.MILD -> "微：[0.15, 0.35)，下界含、上界不含"
            StepLevel.SPOTTED -> "斑：[0.35, 0.60)，下界含、上界不含"
            StepLevel.HEAVY -> "重：[0.60, 0.85)，下界含、上界不含"
            StepLevel.ERODED -> "蚀：[0.85, 1.00]，上下界均含"
            StepLevel.UNKNOWN -> "未定：非法分数，未落入任何阶"
        }
    }
}

/** 模型工厂：非法样统一构造，等级给 UNKNOWN 兜底，区间置 NaN 留痕。 */
object RustStepFactory {
    /** 构造非法模型：原始分数保留，等级与区间走兜底，错误码上位。 */
    fun invalid(degree: Double, code: StepCode): RustStepModel {
        return RustStepModel(
            degree = degree,
            level = StepLevel.UNKNOWN,
            levelIndex = StepLevel.UNKNOWN.index,
            label = StepLevel.UNKNOWN.label,
            lowerBound = Double.NaN,
            upperBound = Double.NaN,
            boundaryNote = code.reason,
            code = code
        )
    }
}
