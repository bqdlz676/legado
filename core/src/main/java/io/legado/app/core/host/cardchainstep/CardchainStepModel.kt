package io.legado.app.core.host.cardchainstep

// 提花阶段层：承载组织复杂度分量、分量贡献、落阶结果与阶段枚举，纯数据结构，不含平台依赖。

/** 错误码：0 可落阶；1 分量非法（负值）；2 分量非有限（NaN/无穷）；3 分量超上限。 */
const val STEP_OK = 0
/** 分量为负：交织密度、色数、回环数都不允许小于 0。 */
const val STEP_ERR_INPUT = 1
/** 分量为 NaN 或无穷：无法参与复杂度加权，直接判非法。 */
const val STEP_ERR_NONFINITE = 2
/** 分量超过工艺上限：密度或色数越界，留待外层复核花型规格。 */
const val STEP_ERR_OVERSIZE = 3

/**
 * 阶段枚举：五档组织，按复杂度上界依次排列。
 * upperBound 为该档包含的复杂度上界，边界值归属规则见 Host 落阶函数注释。
 */
enum class CardchainStage(
    val code: String,
    val label: String,
    val upperBound: Double,
    val order: Int
) {
    PLAIN("plain", "平纹", 2.0, 0),
    TWILL("twill", "斜纹", 5.0, 1),
    SATIN("satin", "缎纹", 8.0, 2),
    JACQUARD("jacquard", "提花", 12.0, 3),
    MULTI("multi", "多重提花", Double.POSITIVE_INFINITY, 4)
}

/**
 * 落阶输入：交织点密度（0–100）、独立纹样色数、回环数。
 * 三个分量共同决定组织复杂度，分量口径在 Host 加权函数中固定。
 */
data class CardchainStepInput(
    val density: Double,
    val colors: Int,
    val repeats: Int
)

/**
 * 落阶结果：阶段代码、阶段名、复杂度、三分量贡献、所在区间、相邻档提示、
 * 是否恰在边界、错误码与说明。
 * 非法输入也返回确定对象，阶段字段回退 PLAIN，不返回 null。
 */
data class CardchainStepResult(
    val stageCode: String,
    val stageLabel: String,
    val complexity: Double,
    val densityPart: Double,
    val colorPart: Double,
    val repeatPart: Double,
    val rangeLower: Double,
    val rangeUpper: Double,
    val nextStageLabel: String,
    val boundaryHit: Boolean,
    val errorCode: Int,
    val message: String
)

/** 工艺上限常量：密度与色数超过即判越界，防止脏分量把复杂度顶出可解释区间。 */
object StepLimits {
    /** 密度上限（0–100 量纲）。 */
    const val MAX_DENSITY = 100.0
    /** 色数上限。 */
    const val MAX_COLORS = 50
    /** 回环数上限。 */
    const val MAX_REPEATS = 100
}
