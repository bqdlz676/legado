package io.legado.app.core.host.stemcrackblank

import kotlin.math.isFinite

/**
 * 兜底归一模型：六种残缺/极端输入各返回确定对象，禁止 null、禁止抛异常。
 * 仅作工艺注记；兜底值为口径常数，不代表成品形制。
 */

/** 合法区间与 form 模块对齐：内径 8–40，钵深 12–70，柄长 20–180。 */
const val BLANK_DIAMETER_MIN = 8.0
const val BLANK_DIAMETER_MAX = 40.0
const val BLANK_DEPTH_MIN = 12.0
const val BLANK_DEPTH_MAX = 70.0
const val BLANK_STEM_MIN = 20.0
const val BLANK_STEM_MAX = 180.0

/** 缺省标称值：非数值与空身回退到区间中位附近的保守口径。 */
const val BLANK_DEFAULT_DIAMETER = 12.0
const val BLANK_DEFAULT_DEPTH = 18.0
const val BLANK_DEFAULT_STEM = 90.0

/** 归一动作类型：无修正 / 夹紧下限 / 夹紧上限 / 回退标称值。 */
enum class BlankAction(val code: Int, val label: String) {
    NONE(0, "无修正"),
    CLAMP_LOWER(1, "夹紧下限"),
    CLAMP_UPPER(2, "夹紧上限"),
    FALLBACK_DEFAULT(3, "回退标称"),
}

/** 六种兜底情形枚举：与批单逐条对应。 */
enum class BlankCase(val code: Int, val label: String) {
    EMPTY_BODY(1, "空斗身"),
    ZERO_DEPTH(2, "零钵深"),
    NEGATIVE_STEM(3, "负柄长"),
    ALL_NAN(4, "参数全NaN"),
    OVER_LARGE(5, "极巨超上限"),
    UNDER_MICRO(6, "极微低于下限");

    companion object {
        /** 按码反查情形：查无回退 null 由 Host 防御，枚举内部不抛异常。 */
        fun fromCode(code: Int): BlankCase? = values().firstOrNull { it.code == code }
    }
}

/** 单字段归一记录：字段名、原值、归一值、动作类型。 */
data class BlankFieldAction(
    val field: String,
    val raw: Double,
    val normalized: Double,
    val action: BlankAction,
)

/** 归一化后的确定形制：三尺寸夹紧到区间，附触发情形、动作记录与是否修正标记。 */
data class BlankCanonical(
    val caseCode: Int,
    val caseLabel: String,
    val diameterMm: Double,
    val depthMm: Double,
    val stemLengthMm: Double,
    val clamped: Boolean,
    val actions: List<BlankFieldAction>,
    val note: String,
)

/** 残缺输入：允许零、负、NaN；Host 负责识别分支并归一。 */
data class BlankInput(
    val bowlInnerDiameterMm: Double,
    val bowlDepthMm: Double,
    val stemLengthMm: Double,
)

/** 夹紧到 [min, max]：非有限值回退缺省值，保证输出确定。 */
fun clampOrDefault(value: Double, min: Double, max: Double, default: Double): Double {
    if (!value.isFinite()) return default
    if (value < min) return min
    if (value > max) return max
    return value
}

/**
 * 判定单字段动作：非有限值记回退标称；低于下限记夹紧下限；高于上限记夹紧上限；否则无修正。
 * 适用条件：min ≤ max 且 default 落在区间内；动作码供统计分向计数。
 */
fun actionOf(value: Double, min: Double, max: Double, default: Double): BlankAction {
    if (!value.isFinite()) return BlankAction.FALLBACK_DEFAULT
    if (value < min) return BlankAction.CLAMP_LOWER
    if (value > max) return BlankAction.CLAMP_UPPER
    return BlankAction.NONE
}

/** 六分支示例输入表：分支码 → 残缺样例，供工厂与测试对照取齐。 */
val BLANK_SAMPLE_INPUTS: Map<Int, BlankInput> = mapOf(
    BlankCase.EMPTY_BODY.code to BlankInput(0.0, 0.0, 0.0),
    BlankCase.ZERO_DEPTH.code to BlankInput(12.0, 0.0, 90.0),
    BlankCase.NEGATIVE_STEM.code to BlankInput(12.0, 18.0, -15.0),
    BlankCase.ALL_NAN.code to BlankInput(Double.NaN, Double.NaN, Double.NaN),
    BlankCase.OVER_LARGE.code to BlankInput(60.0, 90.0, 220.0),
    BlankCase.UNDER_MICRO.code to BlankInput(3.0, 5.0, 8.0),
)

/** 距区间下限的缺口：原值低于下限时记缺口，否则 0.0；非有限值回退 0.0。 */
fun lowerGap(value: Double, min: Double): Double {
    if (!value.isFinite()) return 0.0
    return (min - value).coerceAtLeast(0.0)
}

/** 是否回退到标称值：三尺寸均等于缺省标称即视为纯兜底件。 */
fun isDefaultCanonical(diameter: Double, depth: Double, stem: Double): Boolean {
    return diameter == BLANK_DEFAULT_DIAMETER &&
        depth == BLANK_DEFAULT_DEPTH &&
        stem == BLANK_DEFAULT_STEM
}
