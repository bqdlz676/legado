package io.legado.app.core.host.bellform

import kotlin.math.abs
import kotlin.math.min

/**
 * bellform 形制采样模型：口径—腹深—足高三维输入，输出形制分类、比例与对称性。
 * 为什么单独成模型：Host 只负责判定流程，模型层固定字段与错误口径，
 * 便于 Stats 汇总与测试逐字段对照，避免判定结果在各层之间漂移。
 */

/** 合法尺寸下限（毫米）：小于该值视为残件或录入噪声，不参与形制推断。 */
const val FORM_MIN_MM: Double = 1.0

/** 合法尺寸上限（毫米）：考古登记与拓片量测的常见边界，超出按越界错误码返回。 */
const val FORM_MAX_MM: Double = 10000.0

/** 腹深/口沿径比值下限：低于此值腹深不足，倾向浅腹或高足器形。 */
const val FORM_RATIO_SHALLOW: Double = 0.40

/** 腹深/口沿径比值中限：介于浅腹与深腹之间为侈口宽腹。 */
const val FORM_RATIO_MIDDLE: Double = 0.65

/** 腹深/口沿径比值上限：达到或超过即为深腹器形。 */
const val FORM_RATIO_DEEP: Double = 0.90

/** 足高/腹深比值门槛：足高接近腹深的八成以上按高足鬲形归类。 */
const val FORM_LEG_TALL: Double = 0.80

/** 原始采样三元组：口沿径、腹深、足高，单位毫米；允许暂存未校验的原值。 */
data class RimSample(
    val rimDiameter: Double,
    val bellyDepth: Double,
    val legHeight: Double
)

/** 形制分类枚举：标签用于礼器图谱展示，编号用于汇总计数。 */
enum class FormClass(val label: String) {
    DEEP_BELLY("深腹钟形"),
    WIDE_MOUTH("侈口宽腹"),
    SHALLOW_BELLY("浅腹盆形"),
    TALL_LEG("高足鬲形"),
    ABNORMAL("异形待考")
}

/** 判定错误码：越界与非法入参一律返回错误码对象，不抛异常，保证图谱链路可兜底。 */
enum class FormError(val code: String, val message: String) {
    OK("F00", "采样有效"),
    EMPTY_SAMPLE("F01", "采样三元组全为零，视为空采样"),
    NON_POSITIVE("F02", "存在非正尺寸，无法构成器形"),
    NAN_INPUT("F03", "存在 NaN 尺寸，量测缺失"),
    RIM_TOO_NARROW("F04", "口沿径低于下限"),
    LEG_TOO_SHORT("F05", "足高低于下限"),
    BELLY_TOO_DEEP("F06", "腹深超出上限比例"),
    OUT_OF_RANGE("F07", "尺寸超出登记量程"),
    ABNORMAL_SHAPE("F08", "比例失常，归入异形待考")
}

/** 形制判定结果：比例与对称性均为 [0,1] 附近的确定数值，错误码与原始采样同时保留。 */
data class FormResult(
    val sample: RimSample,
    val formClass: FormClass,
    val bellyToRim: Double,
    val legToBelly: Double,
    val symmetry: Double,
    val error: FormError,
    val note: String
)

/** 形制汇总口径：按分类计数并给出平均比例与平均对称性，供图谱概览使用。 */
data class FormStats(
    val total: Int,
    val valid: Int,
    val invalidCount: Int,
    val byClass: Map<FormClass, Int>,
    val avgBellyToRim: Double,
    val avgSymmetry: Double
)

/** 对称性归一辅助：把偏差比钳到 [0,1]，避免极端样本把对称性算出负数或超过一。 */
fun clamp01(value: Double): Double {
    if (value.isNaN()) return 0.0
    val upper = min(1.0, value)
    return if (upper < 0.0) 0.0 else upper
}

/** 偏差比计算：足高相对腹深中轴的偏离程度，供对称性评分调用。 */
fun deviationRatio(legHeight: Double, bellyDepth: Double): Double {
    if (bellyDepth <= 0.0) return 1.0
    return abs(legHeight - bellyDepth / 2.0) / bellyDepth
}

/** 对称性分级：用于图谱按规整度分组，阈值与对称性评分口径一致。 */
enum class SymmetryGrade(val label: String, val min: Double) {
    BALANCED("匀称", 0.75),
    SLANTED("偏斜", 0.40),
    BROKEN("失称", 0.0)
}

/** 腹深/口径比档位：每条带给出上下界与图谱标签，供比例文本标注。 */
data class FormBand(val label: String, val low: Double, val high: Double)

/** 比例档位表：与 Host 分档阈值同源，避免两处标签口径漂移。 */
fun ratioBands(): List<FormBand> {
    return listOf(
        FormBand("深腹", FORM_RATIO_DEEP, Double.POSITIVE_INFINITY),
        FormBand("宽腹", FORM_RATIO_MIDDLE, FORM_RATIO_DEEP),
        FormBand("浅腹", FORM_RATIO_SHALLOW, FORM_RATIO_MIDDLE),
        FormBand("过浅", 0.0, FORM_RATIO_SHALLOW)
    )
}

/** 对称性分级判定：按阈值从高到低匹配，等值归入高一档，保证评级稳定。 */
fun symmetryGradeOf(symmetry: Double): SymmetryGrade {
    return when {
        symmetry >= SymmetryGrade.BALANCED.min -> SymmetryGrade.BALANCED
        symmetry >= SymmetryGrade.SLANTED.min -> SymmetryGrade.SLANTED
        else -> SymmetryGrade.BROKEN
    }
}

/** 比例档位标签：比值缺失或为负时返回待考，不抛异常。 */
fun ratioBandLabel(bellyToRim: Double): String {
    if (bellyToRim.isNaN() || bellyToRim < 0.0) {
        return "待考"
    }
    val band = ratioBands().firstOrNull { bellyToRim >= it.low && bellyToRim < it.high }
    return band?.label ?: "待考"
}
