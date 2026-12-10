package io.legado.app.core.host.brushwasherform

/**
 * 笔洗形制注记：形制入参与派生量的数据模型。
 * 本包只做笔洗烧制工艺注记，绕开制笔（brushshaft）、砚墨（studio）、陶碗（bowl）、陶瓮（vatform）四包。
 * 单位约定：口径 / 洗深 / 腹径均为厘米（cm），容水量为毫升（mL，1 cm³ = 1 mL）。
 */

/** 形制判定错误码；越界一律返回错误码确定对象，不抛异常。 */
enum class WasherErrorCode {
    /** 入参合法，派生量可直接采用。 */
    OK,

    /** 任一入参为 NaN 或无穷大，浮点不可信，拒绝参与体积运算。 */
    NON_FINITE,

    /** 口径非正：洗口必须有可测量的开口，零或负口径无法成器。 */
    INVALID_MOUTH,

    /** 洗深非正：深度是体积积分的高向变量，为零会造成除零与零体积。 */
    INVALID_DEPTH,

    /** 腹径非正：腹部是笔洗最大截面，非正无几何意义。 */
    INVALID_BELLY,

    /** 任一尺寸超出工艺可烧范围（口径 / 洗深 / 腹径上限见常量区）。 */
    OUT_OF_RANGE,

    /** 腹径窄于口径：笔洗为鼓腹器，腹径须不小于口径，否则形制不成立。 */
    INVALID_RELATION
}

/** 形制工艺常量；边界值在此集中登记，Host 与 Stats 共用同一口径，避免两处各写一套阈值。 */
object WasherSpec {
    /** 口径下限（cm）：小于此值视为微器，超出本注记模型的适用范围。 */
    const val MOUTH_MIN = 0.5

    /** 口径上限（cm）：超过此值已近陶盆，不再归笔洗形制。 */
    const val MOUTH_MAX = 30.0

    /** 洗深下限（cm）：过浅无法蓄水洗笔。 */
    const val DEPTH_MIN = 0.5

    /** 洗深上限（cm）：过深取笔不便，超出笔洗用途。 */
    const val DEPTH_MAX = 20.0

    /** 腹径下限（cm）。 */
    const val BELLY_MIN = 0.5

    /** 腹径上限（cm）。 */
    const val BELLY_MAX = 40.0

    /** 单支笔占用的蓄水容积（mL）：按中小楷笔锋浸润与沥水空间估算的经验值。 */
    const val BRUSH_ALLOWANCE_ML = 8.0

    /** 口径分级阈值（cm）：小于此值为小洗，介于其间为中洗，超过为大洗。 */
    const val SMALL_MOUTH = 8.0
    const val LARGE_MOUTH = 16.0

    /** 单支笔在腹部并置时占用的口径宽度（cm）：用于口径侧笔数估算，与容水笔数对照。 */
    const val PER_BRUSH_DIAMETER = 1.2

    /** 圆筒对照偏差阈值（mL）：圆台估算与直圆柱估算差值超过此值，说明鼓腹明显。 */
    const val BELLY_BULGE_DELTA = 20.0
}

/** 洗口内缘口径分级；分级只做工艺注记，不参与排序。 */
enum class WasherSizeTier {
    /** 小洗：口径小于 SMALL_MOUTH，适用于单支小楷笔。 */
    SMALL,

    /** 中洗：口径介于小、大阈值之间，日常 most 常用形制。 */
    MEDIUM,

    /** 大洗：口径超过 LARGE_MOUTH，可并置多支笔。 */
    LARGE
}

/**
 * 单只笔洗的形制注记结果。
 * @param mouthDiameterCm 输入口径（洗口直径，cm）
 * @param depthCm 输入洗深（器内净高，cm）
 * @param bellyDiameterCm 输入腹径（腹部最宽处直径，cm）
 * @param capacityMl 派生容水量（mL），按圆台体积估算
 * @param rimSlope 洗口内缘坡度：腹部相对洗口的径向扩张除以洗深，无量纲
 * @param brushCount 可容笔支数：容水量除以单支笔占用容积后向下取整，不为负
 * @param sizeTier 口径分级，仅在合法形制下给出可信分级
 * @param bellyAllowanceCm 腹径相对口径的余量（cm），负值只在非法关系下出现
 * @param errorCode 判定错误码；非 OK 时派生量仅供留痕，不可用于工艺决策
 * @param note 中文判语，说明本注记为何成立或为何回退
 */
data class BrushWasherForm(
    val mouthDiameterCm: Double,
    val depthCm: Double,
    val bellyDiameterCm: Double,
    val capacityMl: Double,
    val rimSlope: Double,
    val brushCount: Int,
    val sizeTier: WasherSizeTier,
    val bellyAllowanceCm: Double,
    val errorCode: WasherErrorCode,
    val note: String
)
