package io.legado.app.core.host.swordbladeform

/**
 * 剑身形制数据模型（swordbladeform）。
 * 口径：铸剑—锻淬阶—刃口量，本包只做剑身几何与工时注记，不触及射礼与冶铸包。
 */

/** 错误码：越界、非有限值一律走枚举回传，不抛异常，也不允许除零。 */
enum class FormErrorCode {
    OK,
    LENGTH_OUT_OF_RANGE,
    WIDTH_OUT_OF_RANGE,
    THICKNESS_OUT_OF_RANGE,
    NOT_FINITE,
    NEGATIVE_VALUE
}

/** 形制输入：刃长、刃宽、脊厚，单位毫米。 */
data class BladeFormInput(
    val lengthMm: Double,
    val widthMm: Double,
    val spineThicknessMm: Double
)

/** 形制结果：刃面面积（平方毫米）、锻打次数、研磨工时（小时）、错误码与备注。 */
data class BladeFormResult(
    val faceAreaSqMm: Double,
    val forgingHits: Long,
    val grindHours: Double,
    val errorCode: FormErrorCode,
    val notes: List<String>
)

/** 形制常量：边界取自传统手锻长剑的常见区间，越界即判非法，避免后续公式放大脏数据。 */
object FormBounds {
    const val MIN_LENGTH_MM = 10.0
    const val MAX_LENGTH_MM = 2000.0
    const val MIN_WIDTH_MM = 1.0
    const val MAX_WIDTH_MM = 100.0
    const val MIN_THICKNESS_MM = 0.5
    const val MAX_THICKNESS_MM = 20.0

    /** 每立方毫米金属所需的基础锻打系数：体积越大折叠层数越多，锤击次数随之上升。 */
    const val HITS_PER_VOLUME_UNIT = 0.18
    /** 刃长附加锤击系数：长刃需要更多通身延展，单独按长度补次数。 */
    const val HITS_PER_LENGTH_UNIT = 2.0
    /** 刃面研磨工时系数：面积越大研磨越久。 */
    const val GRIND_PER_AREA_UNIT = 0.06
    /** 脊厚附加研磨系数：脊越厚开刃越费工。 */
    const val GRIND_PER_THICKNESS_UNIT = 1.2

    /** 碳钢密度（克每立方毫米）：用于由体积估算毛坯重量，排料时参考。 */
    const val STEEL_DENSITY_G_PER_CUBIC_MM = 0.00785
    /** 轻量件面积下限：低于此值归入轻量形制。 */
    const val LIGHT_AREA_SQ_MM = 8000.0
    /** 厚重件面积下限：高于此值归入厚重形制。 */
    const val HEAVY_AREA_SQ_MM = 30000.0
}

/** 形制轻重等级：按刃面面积分档，供选柄与配重参考。 */
enum class FormGrade(val label: String) {
    LIGHT("轻量"),
    STANDARD("常规"),
    HEAVY("厚重")
}

/** 几何派生量：截面积、体积、估算重量、刃口厚薄比、重心 fractions、等级。 */
data class FormGeometry(
    val crossSectionSqMm: Double,
    val volumeCubicMm: Double,
    val estimatedWeightG: Double,
    val edgeTaper: Double,
    val balanceFraction: Double,
    val grade: FormGrade
)

/** 形制问题条目：字段名与人类可读说明，用于录入复核清单。 */
data class FormIssue(val field: String, val message: String)
