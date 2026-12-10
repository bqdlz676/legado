package io.legado.app.core.host.countingrodform

/**
 * 算筹形制包：输入筹长、筹径、位数，推算单式摆法用筹数、筹束直径与位数上界。
 * 口径：算筹—布算阶—用筹量工艺注记；绕开权衡四包与权衡器四包，本包只做形制推算。
 */

/** 形制推算的取值上下限：筹长单位毫米，筹径单位毫米，位数为十进制位个数。 */
object FormLimits {
    const val MIN_LENGTH_MM = 10.0
    const val MAX_LENGTH_MM = 300.0
    const val MIN_DIAMETER_MM = 0.1
    const val MAX_DIAMETER_MM = 10.0
    const val MIN_DIGITS = 1
    const val MAX_DIGITS = 36

    /** 每个数字位在筹板上横向占位与筹径的比值：留一成交错间隙，避免相邻筹相碰。 */
    const val SLOT_DIAMETER_RATIO = 1.2

    /** 单式摆法下一位最多五筹（数字 5 或 9 均用五筹），是用筹数上界常数。 */
    const val MAX_RODS_PER_DIGIT = 5

    /** 单式摆法下一位最少一筹（数字 1），是用筹数下界常数。 */
    const val MIN_RODS_PER_DIGIT = 1

    /** 圆筹密铺填充系数：正六边形排列下圆面积占束截面积约九成零七，余量为缝隙。 */
    const val PACKING_FACTOR = 0.907

    /** 束径分档细束上界（毫米）：低于此值归细束。 */
    const val BAND_THIN_MM = 3.0

    /** 束径分档中束上界（毫米）：低于此值归中束，否则归粗束。 */
    const val BAND_MID_MM = 6.0
}

/** 单字摆法用筹数表：1–5 纵筹叠数；6–9 上一筹当五、下置 1–4 筹。 */
val DIGIT_ROD_COUNT: Map<Int, Int> = mapOf(
    1 to 1,
    2 to 2,
    3 to 3,
    4 to 4,
    5 to 5,
    6 to 2,
    7 to 3,
    8 to 4,
    9 to 5
)

/** 入参：筹长（毫米）、筹径（毫米）、待摆位数。 */
data class FormInput(
    val lengthMm: Double,
    val diameterMm: Double,
    val digits: Int
)

/** 束积派生记录：用筹数、等圆束径与束截面积，供备料与束形对照。 */
data class BundleEstimate(
    val rods: Int,
    val bundleDiameterMm: Double,
    val areaMm2: Double
)

/**
 * 出参：ok 与 code 表达越界原因；所有数值字段都给确定兜底值，
 * 调用方按 ok / code 分流，本包不返回 null、不抛异常。
 */
data class FormResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val rodCount: Int,
    val minRodCount: Int,
    val maxRodCount: Int,
    val bundleDiameterMm: Double,
    val bundleAreaMm2: Double,
    val digitUpperBound: Int,
    val coverageRatio: Double
)

/** 错误码表：0 成功；1 长度非法；2 筹径非法；3 位数非法；4 非有限值。 */
object FormCode {
    const val OK = 0
    const val BAD_LENGTH = 1
    const val BAD_DIAMETER = 2
    const val BAD_DIGITS = 3
    const val NON_FINITE = 4
}
